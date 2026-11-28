package ch.zhaw.roomies.config;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import ch.zhaw.roomies.controller.HouseholdController;
import ch.zhaw.roomies.repository.HouseholdRepository;

class EnvironmentAccessIsolationTests {
    @ParameterizedTest
    @CsvSource({
            "DEMO,Roomies,auth0|demo-user,200",
            "DEMO,Roomies,auth0|real-user,403",
            "REAL,RoomiesReal,auth0|demo-user,200",
            "REAL,RoomiesReal,auth0|newly-registered-user,200",
            "REAL,RoomiesReal,google-oauth2|new-user,200"
    })
    void demoIsPrivateWhileRealAcceptsAnyAuthenticatedSubject(
            String mode, String database, String subject, int expectedStatus) {
        HouseholdRepository repository = mock(HouseholdRepository.class);
        when(repository.findAll()).thenReturn(List.of());
        new WebApplicationContextRunner()
                .withUserConfiguration(SecurityConfiguration.class, RoomiesEnvironmentConfiguration.class, TestMvc.class)
                .withBean(HouseholdRepository.class, () -> repository)
                .withBean(JwtDecoder.class, () -> mock(JwtDecoder.class))
                .withPropertyValues("roomies.mode=" + mode, "ROOMIES_DB_NAME=" + database,
                        "spring.mongodb.database=" + database, "roomies.demo-sub=auth0|demo-user")
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
                    // Here JWT verification is mocked; SecurityConfigurationTests covers real signatures.
                    mvc.perform(get("/api/households")).andExpect(status().isUnauthorized());
                    verifyNoInteractions(repository);
                    mvc.perform(get("/api/households").with(jwt().jwt(token -> token.subject(subject))))
                            .andExpect(status().is(expectedStatus));
                    if (expectedStatus == 200) {
                        verify(repository).findAll();
                    } else {
                        verifyNoInteractions(repository);
                    }
                });
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import(HouseholdController.class)
    static class TestMvc {
    }
}
