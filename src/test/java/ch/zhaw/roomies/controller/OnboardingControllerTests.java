package ch.zhaw.roomies.controller;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.config.RoomiesEnvironmentConfiguration;
import ch.zhaw.roomies.config.SecurityConfiguration;
import ch.zhaw.roomies.model.OnboardingRequests.CreateHousehold;
import ch.zhaw.roomies.model.OnboardingRequests.JoinHousehold;
import ch.zhaw.roomies.service.OnboardingService;

@WebMvcTest(controllers = OnboardingController.class,
        properties = {"ROOMIES_MODE=REAL", "ROOMIES_DB_NAME=RoomiesReal",
                "AUTH0_DOMAIN=roomies-test.invalid", "AUTH0_AUDIENCE=https://api.roomies.example"})
@Import({SecurityConfiguration.class, RoomiesEnvironmentConfiguration.class})
class OnboardingControllerTests {
    private static final String SUBJECT = "auth0|test-user";

    @Autowired private MockMvc mvc;
    @MockitoBean private OnboardingService onboarding;
    @MockitoBean private JwtDecoder decoder;

    @Test
    void invalidHouseholdDetailsReturnBadRequest() throws Exception {
        var request = new CreateHousehold("WG", "Teststrasse 1", "Winterthur", "Anna", "invalid-email");
        when(onboarding.createHousehold(SUBJECT, request)).thenThrow(
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid email format."));

        mvc.perform(post("/api/onboarding/households").with(user()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"WG","address":"Teststrasse 1","place":"Winterthur",
                         "displayName":"Anna","email":"invalid-email"}
                        """))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @CsvSource({"'', BAD_REQUEST", "expired-test-code, NOT_FOUND", "valid-test-code, CONFLICT"})
    void joinReturnsTheServiceErrorWithStandardJson(String code, HttpStatus error) throws Exception {
        when(onboarding.join(SUBJECT, new JoinHousehold(code, "Anna", "anna@example.org")))
                .thenThrow(new ResponseStatusException(error));

        var result = mvc.perform(post("/api/onboarding/join").with(user()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"joinCode":"%s","displayName":"Anna","email":"anna@example.org"}
                        """.formatted(code)))
                .andExpect(status().is(error.value())).andReturn();

        // MockMvc exposes sendError but does not dispatch to Boot's error controller automatically.
        mvc.perform(get("/error").accept(MediaType.APPLICATION_JSON).with(request -> {
            request.setDispatcherType(DispatcherType.ERROR);
            request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, result.getResponse().getStatus());
            request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, result.getRequest().getRequestURI());
            return request;
        }))
                .andExpect(status().is(error.value()))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(error.value()))
                .andExpect(jsonPath("$.error").value(error.getReasonPhrase()))
                .andExpect(jsonPath("$.path").value("/api/onboarding/join"))
                .andExpect(jsonPath("$.joinCode").doesNotHaveJsonPath());
    }

    @Test
    void rejectedJoinCodeRotationReturnsForbidden() throws Exception {
        when(onboarding.rotateJoinCode(SUBJECT, "wg")).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN));

        mvc.perform(post("/api/onboarding/households/wg/join-code/rotate").with(user()))
                .andExpect(status().isForbidden());
    }

    private RequestPostProcessor user() {
        return jwt().jwt(token -> token.subject(SUBJECT));
    }
}
