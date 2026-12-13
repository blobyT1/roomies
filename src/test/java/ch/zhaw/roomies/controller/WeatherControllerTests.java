package ch.zhaw.roomies.controller;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import ch.zhaw.roomies.config.RoomiesEnvironmentConfiguration;
import ch.zhaw.roomies.config.SecurityConfiguration;
import ch.zhaw.roomies.model.Household;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberRole;
import ch.zhaw.roomies.model.WeatherDTO;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.service.HouseholdAccessService;
import ch.zhaw.roomies.service.WeatherException;
import ch.zhaw.roomies.service.WeatherService;

class WeatherControllerTests {
    private static final String DEMO_SUBJECT = "auth0|demo-owner";
    private static final String HOUSEHOLD = "test-household";
    private static final String WEATHER = "/api/households/{id}/weather";

    private final MemberRepository members = mock(MemberRepository.class);
    private final HouseholdRepository households = mock(HouseholdRepository.class);
    private final WeatherService weather = mock(WeatherService.class);

    @Test
    void realAllowlistAndActiveMembershipProtectWeatherBeforeReadingAnything() {
        String admin = "auth0|admin";
        String member = "auth0|member";
        String inactive = "auth0|inactive";
        String outside = "auth0|outside";
        authorize(admin, HOUSEHOLD, MemberRole.ADMIN);
        authorize(member, HOUSEHOLD, MemberRole.MEMBER);
        Member removed = mock(Member.class);
        when(members.findByAuth0UserIdAndHouseholdId(inactive, HOUSEHOLD)).thenReturn(Optional.of(removed));
        when(households.findById(HOUSEHOLD)).thenReturn(Optional.of(new Household("WG", "Teststrasse 1", "Winterthur")));
        when(weather.weatherFor("Winterthur")).thenReturn(fixture());

        context("REAL").run(application -> {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(application).apply(springSecurity()).build();
            mvc.perform(get(WEATHER, HOUSEHOLD)).andExpect(status().isUnauthorized());
            for (String subject : new String[] { outside, inactive, DEMO_SUBJECT }) {
                mvc.perform(get(WEATHER, HOUSEHOLD).with(jwt().jwt(token -> token.subject(subject))))
                        .andExpect(status().isForbidden());
            }
            mvc.perform(post(WEATHER, HOUSEHOLD).with(jwt().jwt(token -> token.subject(admin))))
                    .andExpect(status().isForbidden());
            mvc.perform(get(WEATHER, "x".repeat(129)).with(jwt().jwt(token -> token.subject(member))))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_HOUSEHOLD_ID"));
            verifyNoInteractions(households, weather);

            for (String subject : new String[] { admin, member }) {
                mvc.perform(get(WEATHER, HOUSEHOLD).with(jwt().jwt(token -> token.subject(subject))))
                        .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store, private"))
                        .andExpect(jsonPath("$.location.name").value("Winterthur"))
                        .andExpect(jsonPath("$.current.precipitation").value(0.0))
                        .andExpect(jsonPath("$.forecast.length()").value(5))
                        .andExpect(jsonPath("$.forecast[0].date").value("2026-12-13"))
                        .andExpect(jsonPath("$.source").value("Open-Meteo"));
            }
            verify(weather, times(2)).weatherFor("Winterthur");
        });
    }

    @Test
    void demoUsesItsOwnHouseholdsAndReturnsSafeLocationAndProviderErrors() {
        when(households.findById(HOUSEHOLD)).thenReturn(Optional.of(new Household("Demo WG", "Nebenstrasse 1", "8400")));
        when(weather.weatherFor("8400")).thenReturn(fixture())
                .thenThrow(new WeatherException(HttpStatus.UNPROCESSABLE_CONTENT, "LOCATION_UNAVAILABLE", "Unbekannter Ort."))
                .thenThrow(new WeatherException(HttpStatus.SERVICE_UNAVAILABLE, "WEATHER_UNAVAILABLE", "Wetter nicht verfügbar."));

        context("DEMO").run(application -> {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(application).apply(springSecurity()).build();
            mvc.perform(get(WEATHER, HOUSEHOLD).with(jwt().jwt(token -> token.subject("auth0|real-user"))))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(households, weather);

            var demo = jwt().jwt(token -> token.subject(DEMO_SUBJECT));
            mvc.perform(get(WEATHER, "missing").with(demo)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("HOUSEHOLD_NOT_FOUND"));
            mvc.perform(get(WEATHER, HOUSEHOLD).with(demo)).andExpect(status().isOk());
            mvc.perform(get(WEATHER, HOUSEHOLD).with(demo)).andExpect(status().is(422))
                    .andExpect(jsonPath("$.code").value("LOCATION_UNAVAILABLE"));
            mvc.perform(get(WEATHER, HOUSEHOLD).with(demo)).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("WEATHER_UNAVAILABLE"));
            verifyNoInteractions(members);
        });
    }

    private void authorize(String subject, String household, MemberRole role) {
        when(members.findByAuth0UserIdAndHouseholdId(subject, household)).thenReturn(Optional.of(
                Member.linkedToAuth0("Test Member", "test@example.test", household, subject, role)));
    }

    private WebApplicationContextRunner context(String mode) {
        String database = "REAL".equals(mode) ? "RoomiesReal" : "Roomies";
        return new WebApplicationContextRunner()
                .withUserConfiguration(SecurityConfiguration.class, RoomiesEnvironmentConfiguration.class, TestMvc.class)
                .withPropertyValues("roomies.mode=" + mode, "ROOMIES_DB_NAME=" + database,
                        "spring.mongodb.database=" + database, "roomies.demo-sub=" + DEMO_SUBJECT)
                .withBean(MemberRepository.class, () -> members)
                .withBean(HouseholdRepository.class, () -> households)
                .withBean(WeatherService.class, () -> weather)
                .withBean(JwtDecoder.class, () -> mock(JwtDecoder.class));
    }

    private WeatherDTO fixture() {
        return new WeatherDTO(new WeatherDTO.Location("Winterthur", "Switzerland", "Zurich", "Europe/Zurich"),
                new WeatherDTO.Current(7.0, null, 40, 8.0, 0.0, 0, "Klar", "CLEAR", true,
                        OffsetDateTime.parse("2026-12-13T12:00:00+01:00")),
                IntStream.range(0, 5).mapToObj(offset -> new WeatherDTO.Day(LocalDate.of(2026, 12, 13).plusDays(offset),
                        2.0, 7.0, 0, "Klar", "CLEAR", 0, 0.0, 0.0, 8.0, 12.0, "Haushaltstipp")).toList(),
                Instant.parse("2026-12-13T11:05:00Z"), "Open-Meteo");
    }

    @EnableWebMvc
    @TestConfiguration(proxyBeanMethods = false)
    @Import({ WeatherController.class, HouseholdAccessService.class })
    static class TestMvc {
    }
}
