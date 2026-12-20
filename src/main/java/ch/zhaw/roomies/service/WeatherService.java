package ch.zhaw.roomies.service;

import static ch.zhaw.roomies.service.WeatherException.unavailable;

import java.text.Normalizer;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriBuilder;

import ch.zhaw.roomies.model.GeocodingResponseDTO;
import ch.zhaw.roomies.model.GeocodingResponseDTO.Result;
import ch.zhaw.roomies.model.WeatherDTO;
import ch.zhaw.roomies.model.WeatherDTO.Current;
import ch.zhaw.roomies.model.WeatherDTO.Day;
import ch.zhaw.roomies.model.WeatherDTO.Location;
import ch.zhaw.roomies.model.WeatherForecastResponseDTO;
import ch.zhaw.roomies.model.WeatherForecastResponseDTO.Daily;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class WeatherService {
    private static final String COUNTRY = "CH";
    private static final int DAYS = 5;
    private static final int CACHE_CAPACITY = 128;
    private static final Pattern PLACE = Pattern.compile("(?:(?<postal>[1-9][0-9]{3})(?: |$))?"
            + "(?<name>\\p{L}[\\p{L}\\p{M} .’'\\-]*\\p{L})?");
    private static final String CURRENT_FIELDS =
            "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code,wind_speed_10m";
    private static final String DAILY_FIELDS = "weather_code,temperature_2m_max,temperature_2m_min,"
            + "precipitation_probability_max,precipitation_sum,snowfall_sum,wind_speed_10m_max,wind_gusts_10m_max";

    private final WebClient geocoding;
    private final WebClient forecast;
    private final HouseholdTipService tips;
    private final Clock clock;
    private final Duration timeout;
    private final Duration geocodingTtl;
    private final Duration forecastTtl;
    private final WeatherCache<Place, Result> locations = new WeatherCache<>(CACHE_CAPACITY);
    // The forecast options and units are the same for every caller of this cache.
    private final WeatherCache<Coordinates, Forecast> forecasts = new WeatherCache<>(CACHE_CAPACITY);

    public WeatherDTO weatherFor(String householdPlace) {
        Place place = parsePlace(householdPlace);
        Result result = locations.get(place, clock, geocodingTtl, value -> true, () -> resolve(place));
        Coordinates coordinates = new Coordinates(result.latitude(), result.longitude());
        Forecast weather = forecasts.get(coordinates, clock, forecastTtl,
                value -> value.days().getFirst().date().equals(today(value.zone())), () -> retrieve(coordinates));
        return new WeatherDTO(new Location(result.name(), result.country(), result.admin1(), weather.zone().getId()),
                weather.current(), weather.days(), weather.updatedAt(), "Open-Meteo");
    }

    private Place parsePlace(String raw) {
        if (raw == null || raw.length() > 100) throw invalidLocation();
        String normalized = Normalizer.normalize(raw, Normalizer.Form.NFC)
                .replaceAll("[\\p{Zs}\\t]+", " ").strip();
        var matcher = PLACE.matcher(normalized);
        if (normalized.isEmpty() || !matcher.matches()) throw invalidLocation();
        return new Place(COUNTRY, matcher.group("postal"),
                matcher.group("name") == null ? null : nameKey(matcher.group("name")));
    }

    private Result resolve(Place place) {
        Place lookup = place;
        List<Result> candidates = search(lookup);
        if (candidates.isEmpty() && lookup.postal() != null && lookup.name() != null) {
            lookup = new Place(place.country(), null, place.name());
            candidates = search(lookup);
        }
        List<Result> matches = new ArrayList<>();
        for (Result candidate : candidates) {
            if (candidate == null || candidate.name() == null || candidate.name().isBlank()
                    || candidate.countryCode() == null) throw unavailable();
            if (!lookup.country().equals(candidate.countryCode())) continue;
            if (lookup.name() != null && !lookup.name().equals(nameKey(candidate.name()))) continue;
            // The API accepts an exact postal code as the search term. Cross-check explicit codes when supplied.
            if (lookup.postal() != null && candidate.postcodes() != null
                    && !candidate.postcodes().contains(lookup.postal())) continue;

            if (!validCoordinate(candidate.latitude(), 90) || !validCoordinate(candidate.longitude(), 180)
                    || candidate.country() == null || candidate.country().isBlank()) throw unavailable();
            toZone(candidate.timezone());
            if (matches.stream().noneMatch(existing -> sameLocation(existing, candidate))) matches.add(candidate);
        }
        if (matches.isEmpty()) throw invalidLocation();
        if (matches.size() > 1) {
            if (lookup.postal() == null) {
                // GeoNames can return facilities with the same name as a populated place.
                List<Result> populatedPlaces = matches.stream()
                        .filter(candidate -> candidate.featureCode() != null && candidate.featureCode().startsWith("PPL"))
                        .toList();
                if (populatedPlaces.size() == 1) return populatedPlaces.getFirst();
            }
            throw new WeatherException(HttpStatus.UNPROCESSABLE_CONTENT, "LOCATION_AMBIGUOUS",
                    "Der Haushaltsort ist mehrdeutig. Gib die Schweizer Postleitzahl und den Ortsnamen an.");
        }
        return matches.getFirst();
    }

    private List<Result> search(Place place) {
        String term = place.postal() == null ? place.name() : place.postal();
        GeocodingResponseDTO response = fetch(geocoding, uri -> uri.path("/v1/search")
                .queryParam("name", "{term}").queryParam("count", 10).queryParam("language", "en")
                .queryParam("format", "json").queryParam("countryCode", place.country()).build(term),
                GeocodingResponseDTO.class);
        if (Boolean.TRUE.equals(response.error()) || (response.results() == null && response.generationTime() == null)) {
            throw unavailable();
        }
        return response.results() == null ? List.of() : response.results();
    }

    private boolean sameLocation(Result a, Result b) {
        return (a.id() != null && a.id().equals(b.id()))
                || (Math.abs(a.latitude() - b.latitude()) < 0.0005 && Math.abs(a.longitude() - b.longitude()) < 0.0005);
    }

    private String nameKey(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('’', '\'').toLowerCase(Locale.ROOT);
    }

    private boolean validCoordinate(Double value, double limit) {
        return value != null && Double.isFinite(value) && Math.abs(value) <= limit;
    }

    private Forecast retrieve(Coordinates coordinates) {
        WeatherForecastResponseDTO response = fetch(forecast, uri -> uri.path("/v1/forecast")
                .queryParam("latitude", coordinates.latitude()).queryParam("longitude", coordinates.longitude())
                .queryParam("current", CURRENT_FIELDS).queryParam("daily", DAILY_FIELDS)
                .queryParam("forecast_days", DAYS).queryParam("timezone", "auto")
                .queryParam("temperature_unit", "celsius").queryParam("wind_speed_unit", "kmh")
                .queryParam("precipitation_unit", "mm").build(), WeatherForecastResponseDTO.class);
        if (Boolean.TRUE.equals(response.error()) || response.current() == null || response.daily() == null) {
            throw unavailable();
        }
        ZoneId zone = toZone(response.timezone());
        Instant retrievedAt = clock.instant();
        return new Forecast(zone, current(response.current(), zone),
                days(response.daily(), retrievedAt.atZone(zone).toLocalDate()), retrievedAt);
    }

    private Current current(WeatherForecastResponseDTO.Current data, ZoneId zone) {
        OffsetDateTime observedAt;
        try {
            if (data.time() == null) throw unavailable();
            observedAt = LocalDateTime.parse(data.time()).atZone(zone).toOffsetDateTime();
        } catch (DateTimeException failure) {
            throw unavailable();
        }
        if (data.isDay() != null && data.isDay() != 0 && data.isDay() != 1) throw unavailable();
        WeatherCondition condition = WeatherCondition.from(data.weatherCode());
        return new Current(finite(data.temperature()), finite(data.apparentTemperature()), percent(data.humidity()),
                nonnegative(data.windSpeed()), nonnegative(data.precipitation()), data.weatherCode(),
                condition.getLabel(), condition.name(), data.isDay() == null ? null : data.isDay() == 1, observedAt);
    }

    private List<Day> days(Daily data, LocalDate today) {
        for (List<?> column : new List<?>[] { data.time(), data.weatherCode(), data.minTemperature(),
                data.maxTemperature(), data.precipitationProbability(), data.precipitationSum(), data.snowfallSum(),
                data.maxWindSpeed(), data.maxWindGusts() }) {
            if (column == null || column.size() != DAYS) throw unavailable();
        }
        List<Day> days = new ArrayList<>(DAYS);
        for (int i = 0; i < DAYS; i++) {
            LocalDate date = today.plusDays(i);
            if (!date.toString().equals(data.time().get(i))) throw unavailable();
            Integer code = data.weatherCode().get(i);
            WeatherCondition condition = WeatherCondition.from(code);
            Double maxTemp = finite(data.maxTemperature().get(i));
            Integer probability = percent(data.precipitationProbability().get(i));
            Double precipitation = nonnegative(data.precipitationSum().get(i));
            Double snowfall = nonnegative(data.snowfallSum().get(i));
            Double wind = nonnegative(data.maxWindSpeed().get(i));
            Double gusts = nonnegative(data.maxWindGusts().get(i));
            days.add(new Day(date, finite(data.minTemperature().get(i)), maxTemp, code, condition.getLabel(),
                    condition.name(), probability, precipitation, snowfall, wind, gusts,
                    tips.tip(condition, maxTemp, probability, precipitation, snowfall, wind, gusts)));
        }
        return List.copyOf(days);
    }

    private Double finite(Double value) {
        if (value != null && !Double.isFinite(value)) throw unavailable();
        return value;
    }

    private Double nonnegative(Double value) {
        if (finite(value) != null && value < 0) throw unavailable();
        return value;
    }

    private Integer percent(Integer value) {
        if (value != null && (value < 0 || value > 100)) throw unavailable();
        return value;
    }

    private LocalDate today(ZoneId zone) {
        return LocalDate.now(clock.withZone(zone));
    }

    private ZoneId toZone(String name) {
        try {
            if (name == null) throw unavailable();
            return ZoneId.of(name);
        } catch (DateTimeException failure) {
            throw unavailable();
        }
    }

    private <T> T fetch(WebClient client, Function<UriBuilder, java.net.URI> uri, Class<T> type) {
        T body;
        try {
            body = client.get().uri(uri).retrieve().bodyToMono(type).block(timeout);
        } catch (RuntimeException failure) {
            throw unavailable();
        }
        if (body == null) throw unavailable();
        return body;
    }

    private WeatherException invalidLocation() {
        return new WeatherException(HttpStatus.UNPROCESSABLE_CONTENT, "LOCATION_UNAVAILABLE",
                "Für diesen Haushaltsort gibt es keine Wetterdaten. Prüfe den Schweizer Ort oder die Postleitzahl.");
    }

    private record Place(String country, String postal, String name) {
    }

    private record Coordinates(double latitude, double longitude) {
    }

    private record Forecast(ZoneId zone, Current current, List<Day> days, Instant updatedAt) {
    }
}
