package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriComponentsBuilder;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

class WeatherServiceTests {
    private static final String WINTERTHUR = location(1, "Winterthur", "47.50564", "CH", "8400");
    private final AtomicReference<Instant> time = new AtomicReference<>(Instant.parse("2026-12-13T10:05:00Z"));
    private final Clock clock = new TestClock(time, ZoneOffset.UTC);
    private final List<URI> geocodingRequests = new ArrayList<>();
    private final List<URI> forecastRequests = new ArrayList<>();
    private final Map<String, String> geocodingOverrides = new HashMap<>();
    private String geocoding = locations(WINTERTHUR);
    private String forecast;
    private HttpStatus forecastStatus = HttpStatus.OK;
    private boolean timeout;

    private final WeatherService service = new WeatherService(client(geocodingRequests, false),
            client(forecastRequests, true), new HouseholdTipService(), clock, Duration.ofMillis(250),
            Duration.ofDays(1), Duration.ofMinutes(30));

    @ParameterizedTest
    @CsvSource({"Winterthur,winterthur", "8400,8400", "8400 Winterthur,8400", "Zürich,zurich"})
    void resolvesSwissPlacesAndMapsFiveDays(String place, String query) {
        if (place.equals("Zürich")) geocoding = locations(location(2, "Zurich", "47.4", "CH", "8000"));
        var weather = service.weatherFor(place);

        assertEquals("/v1/search", geocodingRequests.getFirst().getPath());
        assertEquals("name=" + query + "&count=10&language=en&format=json&countryCode=CH",
                geocodingRequests.getFirst().getQuery());
        assertEquals(1, geocodingRequests.size());
        assertEquals("/v1/forecast", forecastRequests.getFirst().getPath());
        String options = forecastRequests.getFirst().getQuery();
        assertTrue(options.contains("forecast_days=5&timezone=auto&temperature_unit=celsius&wind_speed_unit=kmh&precipitation_unit=mm"));
        assertTrue(options.contains("relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code"));
        assertTrue(options.contains("wind_speed_10m_max,wind_gusts_10m_max"));
        assertEquals("Europe/Zurich", weather.location().timezone());
        assertEquals("2026-12-13T11:00+01:00", weather.current().observedAt().toString());
        assertEquals(time.get(), weather.updatedAt());
        assertEquals("Open-Meteo", weather.source());
        assertEquals(0.0, weather.current().precipitation());
        assertNull(weather.current().humidity());
        assertEquals(5, weather.forecast().size());
        assertEquals(LocalDate.of(2026, 12, 13), weather.forecast().getFirst().date());
        assertEquals(LocalDate.of(2026, 12, 17), weather.forecast().getLast().date());
        assertEquals(0, weather.forecast().getFirst().precipitationProbability());
        assertNull(weather.forecast().get(1).precipitationProbability());
        assertEquals("UNKNOWN", weather.forecast().getLast().conditionCategory());
    }

    @Test
    void rejectsOtherCountriesAndDeduplicatesEquivalentCoordinates() {
        geocoding = locations(location(2, "Winterthur", "48.0", "DE", "8400"), WINTERTHUR,
                location(3, "Winterthur", "47.50565", "CH", "8400"));
        assertEquals("Winterthur", service.weatherFor("8400 Winterthur").location().name());
        assertTrue(forecastRequests.getFirst().getQuery().contains("latitude=47.50564&longitude=8.72413"));
    }

    @Test
    void refusesAmbiguousAndMismatchedLocations() {
        geocoding = locations(WINTERTHUR, location(2, "Winterthur", "47.60", "CH", "8401"));
        assertEquals("LOCATION_AMBIGUOUS", failure("Winterthur").getCode());
        assertEquals("LOCATION_UNAVAILABLE", failure("8400 Zürich").getCode());
        assertEquals("LOCATION_UNAVAILABLE", failure("8000 Winterthur").getCode());
        assertEquals(3, geocodingRequests.size());
        assertTrue(forecastRequests.isEmpty());
    }

    @Test
    void fallsBackToCityWhenPostalCodeHasNoResults() {
        geocodingOverrides.put("8401", "{\"generationtime_ms\":0.1}");
        geocoding = locations(location(2, "Winterthur", "47.515", "CH", "8401", "AIRF"), WINTERTHUR);

        assertEquals("Winterthur", service.weatherFor("8401 Winterthur").location().name());

        assertEquals(2, geocodingRequests.size());
        assertTrue(geocodingRequests.getFirst().getQuery().startsWith("name=8401&"));
        assertTrue(geocodingRequests.getLast().getQuery().startsWith("name=winterthur&"));
        assertTrue(forecastRequests.getFirst().getQuery().contains("latitude=47.50564&longitude=8.72413"));
    }

    @Test
    void refusesAmbiguousCityAfterPostalCodeHasNoResults() {
        geocodingOverrides.put("8401", locations());
        geocoding = locations(WINTERTHUR, location(2, "Winterthur", "47.60", "CH", "8402"));

        assertEquals("LOCATION_AMBIGUOUS", failure("8401 Winterthur").getCode());
        assertEquals(2, geocodingRequests.size());
        assertTrue(forecastRequests.isEmpty());
    }

    @Test
    void skipsNameLookupAfterPostalCodeProviderFailure() {
        geocodingOverrides.put("8401", "{\"error\":true}");

        assertEquals("WEATHER_UNAVAILABLE", failure("8401 Winterthur").getCode());
        assertEquals(1, geocodingRequests.size());
        assertTrue(forecastRequests.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\t", "Wiesenweg 1, 8400 Winterthur", "Winterthur&countryCode=DE", "name@example.org"})
    void invalidPlaceIsNeverSent(String place) {
        assertEquals(422, failure(place).getStatus().value());
        assertTrue(geocodingRequests.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"results\":[]}", "{\"generationtime_ms\":0.1}"})
    void emptySearchIsUnresolvable(String response) {
        geocoding = response;
        assertEquals(422, failure("Winterthur").getStatus().value());
        assertEquals(422, failure("8401").getStatus().value());
        assertEquals(2, geocodingRequests.size());
        assertTrue(forecastRequests.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"91", "null", "\"NaN\""})
    void invalidCoordinatesAreUpstreamFailure(String latitude) {
        geocoding = locations(location(1, "Winterthur", latitude, "CH", "8400"));
        assertEquals(503, failure("Winterthur").getStatus().value());
        assertTrue(forecastRequests.isEmpty());
    }

    @Test
    void invalidProviderResponseIsNotCached() {
        geocoding = "{}";
        assertEquals(503, failure("Winterthur").getStatus().value());
        geocoding = locations(WINTERTHUR);
        forecast = fixture().replace("[0,61,71,95,999]", "[0]");
        assertEquals(503, failure("Winterthur").getStatus().value());
        forecast = "malformed";
        assertEquals(503, failure("Winterthur").getStatus().value());
        forecast = "{\"timezone\":\"Europe/Zurich\"}";
        assertEquals(503, failure("Winterthur").getStatus().value());
        forecast = fixture().replace("Europe/Zurich", "Invalid/Timezone");
        assertEquals(503, failure("Winterthur").getStatus().value());
        forecast = null;
        assertEquals(5, service.weatherFor("Winterthur").forecast().size());
        assertEquals(2, geocodingRequests.size());
        assertEquals(5, forecastRequests.size());
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 429, 500})
    void providerErrorsAreUnavailable(int status) {
        forecastStatus = HttpStatus.valueOf(status);
        assertEquals("WEATHER_UNAVAILABLE", failure("Winterthur").getCode());
    }

    @Test
    void boundsAnUnresponsiveProvider() {
        timeout = true;
        assertTimeout(Duration.ofSeconds(5), () -> assertEquals(503, failure("8400").getStatus().value()));
    }

    @Test
    void normalizedPlacesReuseGeocodingAndForecastUntilTheirOwnExpiry() {
        var first = service.weatherFor(" Winterthur ");
        assertEquals(first, service.weatherFor("WINTERTHUR"));
        assertEquals(first, service.weatherFor("8400 Winterthur"));
        assertEquals(2, geocodingRequests.size());
        assertEquals(1, forecastRequests.size());

        time.updateAndGet(instant -> instant.plus(Duration.ofMinutes(30)));
        assertEquals(time.get(), service.weatherFor("Winterthur").updatedAt());
        assertEquals(2, geocodingRequests.size());
        assertEquals(2, forecastRequests.size());

        time.updateAndGet(instant -> instant.plus(Duration.ofDays(1)));
        service.weatherFor("Winterthur");
        assertEquals(3, geocodingRequests.size());
        assertEquals(3, forecastRequests.size());
    }

    @Test
    void aDifferentLocationUsesItsOwnCoordinates() {
        service.weatherFor("Winterthur");
        geocoding = locations(location(2, "Zurich", "47.4", "CH", "8000"));
        assertEquals("Zurich", service.weatherFor("Zürich").location().name());
        assertTrue(forecastRequests.getLast().getQuery().contains("latitude=47.4&"));
    }

    @Test
    void midnightInReturnedTimezoneExpiresForecastEvenWithinTtl() {
        time.set(Instant.parse("2026-12-13T22:55:00Z"));
        assertEquals("2026-12-13", service.weatherFor("8400").forecast().getFirst().date().toString());
        time.set(Instant.parse("2026-12-13T23:00:00Z"));
        assertEquals("2026-12-14", service.weatherFor("8400").forecast().getFirst().date().toString());
        assertEquals(2, forecastRequests.size());
        assertEquals(1, geocodingRequests.size());
    }

    private WeatherException failure(String place) {
        return assertThrows(WeatherException.class, () -> service.weatherFor(place));
    }

    private WebClient client(List<URI> requests, boolean forForecast) {
        return WebClient.builder().baseUrl("https://provider.test")
                .exchangeFunction(request -> {
                    requests.add(request.url());
                    if (forForecast && timeout) return Mono.never();
                    String searchTerm = UriComponentsBuilder.fromUri(request.url())
                            .build().getQueryParams().getFirst("name");
                    String body = forForecast ? (forecast == null ? fixture() : forecast)
                            : geocodingOverrides.getOrDefault(searchTerm, geocoding);
                    return Mono.just(ClientResponse.create(forForecast ? forecastStatus : HttpStatus.OK)
                            .header(HttpHeaders.CONTENT_TYPE, "application/json")
                            .body(body).build());
                }).build();
    }

    private static String location(int id, String name, String lat, String country, String postal) {
        return location(id, name, lat, country, postal, "PPLA2");
    }

    private static String location(int id, String name, String lat, String country, String postal, String featureCode) {
        return """
                {"id":%d,"name":"%s","latitude":%s,"longitude":8.72413,"country":"Switzerland",
                 "country_code":"%s","timezone":"Europe/Zurich","admin1":"Zurich","postcodes":["%s"],"feature_code":"%s"}
                """.formatted(id, name, lat, country, postal, featureCode);
    }

    private static String locations(String... locations) {
        return "{\"results\":[" + String.join(",", locations) + "]}";
    }

    private String fixture() {
        LocalDate day = LocalDate.now(clock.withZone(ZoneId.of("Europe/Zurich")));
        return """
                {"timezone":"Europe/Zurich","current":{"time":"%sT11:00","temperature_2m":0,
                  "relative_humidity_2m":null,"apparent_temperature":-1,"is_day":1,
                  "precipitation":0,"weather_code":2,"wind_speed_10m":8},
                 "daily":{"time":["%s","%s","%s","%s","%s"],"weather_code":[0,61,71,95,999],
                  "temperature_2m_max":[18,13,1,9,null],"temperature_2m_min":[2,4,-1,-2,0],
                  "precipitation_probability_max":[0,null,5,100,0],"precipitation_sum":[0,1,0,5,0],
                  "snowfall_sum":[0,0,1,0,null],"wind_speed_10m_max":[0,30,20,10,10],
                  "wind_gusts_10m_max":[0,40,30,60,20]}}
                """.formatted(day, day, day.plusDays(1), day.plusDays(2), day.plusDays(3), day.plusDays(4));
    }

    @RequiredArgsConstructor
    private static class TestClock extends Clock {
        private final AtomicReference<Instant> time;
        private final ZoneId zone;

        @Override public Instant instant() { return time.get(); }
        @Override public ZoneId getZone() { return zone; }
        @Override public Clock withZone(ZoneId newZone) { return new TestClock(time, newZone); }
    }
}
