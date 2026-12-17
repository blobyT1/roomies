package ch.zhaw.roomies.config;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import ch.zhaw.roomies.controller.HouseholdController;
import ch.zhaw.roomies.controller.OnboardingController;
import ch.zhaw.roomies.model.MemberRole;
import ch.zhaw.roomies.model.OnboardingRequests.JoinHousehold;
import ch.zhaw.roomies.model.OnboardingRequests.CreateHousehold;
import ch.zhaw.roomies.model.OnboardingResponses.JoinCode;
import ch.zhaw.roomies.model.OnboardingResponses.Membership;
import ch.zhaw.roomies.model.OnboardingResponses.CreatedHousehold;
import ch.zhaw.roomies.model.OnboardingResponses.JoinedHousehold;
import ch.zhaw.roomies.model.Household;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.service.HouseholdAccessService;
import ch.zhaw.roomies.service.OnboardingService;

import java.time.Instant;

class EnvironmentAccessIsolationTests {
    @ParameterizedTest
    @CsvSource({
            "DEMO,Roomies,auth0|demo-user,200",
            "DEMO,Roomies,auth0|real-user,403",
            "REAL,RoomiesReal,auth0|demo-user,200",
            "REAL,RoomiesReal,auth0|newly-registered-user,200",
            "REAL,RoomiesReal,google-oauth2|new-user,200"
    })
    void householdRouteIsPrivateInDemoAndReturnsEmptyForNewRealUsers(
            String mode, String database, String subject, int expectedStatus) {
        HouseholdRepository repository = mock(HouseholdRepository.class);
        when(repository.findAll()).thenReturn(List.of());
        new WebApplicationContextRunner()
                .withUserConfiguration(SecurityConfiguration.class, RoomiesEnvironmentConfiguration.class, TestMvc.class)
                .withBean(HouseholdRepository.class, () -> repository)
                .withBean(MemberRepository.class, () -> mock(MemberRepository.class))
                .withBean(OnboardingService.class, () -> mock(OnboardingService.class))
                .withBean(JwtDecoder.class, () -> mock(JwtDecoder.class))
                .withPropertyValues("roomies.mode=" + mode, "ROOMIES_DB_NAME=" + database,
                        "spring.mongodb.database=" + database, "roomies.demo-sub=auth0|demo-user",
                        "roomies.super-admin-sub=auth0|demo-user")
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
                    // Here JWT verification is mocked; SecurityConfigurationTests covers real signatures.
                    mvc.perform(get("/api/households")).andExpect(status().isUnauthorized());
                    verifyNoInteractions(repository);
                    mvc.perform(get("/api/households").with(jwt().jwt(token -> token.subject(subject))))
                            .andExpect(status().is(expectedStatus));
                    if (expectedStatus == 200 && "DEMO".equals(mode)) {
                        verify(repository).findAll();
                        mvc.perform(get("/api/super-admin/households").with(jwt().jwt(token -> token.subject(subject))))
                                .andExpect(status().isForbidden());
                        mvc.perform(get("/api/households").with(jwt().jwt(token -> token.subject(subject)))
                                .header(SuperAdminFilter.ACTING_MEMBER_HEADER, "member"))
                                .andExpect(status().isForbidden());
                        verifyNoMoreInteractions(repository);
                    } else {
                        verifyNoInteractions(repository);
                    }
                });
    }

    @ParameterizedTest
    @CsvSource({"REAL,RoomiesReal", "DEMO,Roomies"})
    void onboardingUsesVerifiedIdentityAndOnlyRealMayReachItsRoutes(String mode, String database) {
        boolean real = "REAL".equals(mode);
        String subject = "auth0|demo-user";
        OnboardingService service = mock(OnboardingService.class);
        HouseholdRepository repository = mock(HouseholdRepository.class);
        JwtDecoder decoder = mock(JwtDecoder.class);
        when(decoder.decode("invalid")).thenThrow(new BadJwtException("Test invalid token"));
        Household household = new Household("WG", "Teststrasse 1", "Winterthur");
        household.setJoinCodeHash("internal-hash");
        household.setJoinCodeExpiresAt(Instant.parse("2027-01-01T00:00:00Z"));
        JoinCode code = new JoinCode("test-join-code", household.getJoinCodeExpiresAt());
        Membership membership = new Membership("household", "WG", "member", "Anna", MemberRole.ADMIN);
        when(service.createHousehold(eq(subject), any())).thenReturn(new CreatedHousehold(household, membership, code));
        when(service.join(eq(subject), any())).thenReturn(new JoinedHousehold(household, membership));
        when(service.rotateJoinCode(subject, "household")).thenReturn(code);
        when(service.memberships(subject)).thenReturn(List.of(membership));

        new WebApplicationContextRunner()
                .withUserConfiguration(SecurityConfiguration.class, RoomiesEnvironmentConfiguration.class, TestMvc.class)
                .withBean(HouseholdRepository.class, () -> repository)
                .withBean(MemberRepository.class, () -> mock(MemberRepository.class))
                .withBean(OnboardingService.class, () -> service)
                .withBean(JwtDecoder.class, () -> decoder)
                .withPropertyValues("roomies.mode=" + mode, "ROOMIES_DB_NAME=" + database,
                        "spring.mongodb.database=" + database, "roomies.demo-sub=" + subject)
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
                    String root = "/api/onboarding";
                    var authenticated = jwt().jwt(token -> token.subject(subject));
                    mvc.perform(get(root + "/memberships")).andExpect(status().isUnauthorized());
                    mvc.perform(get(root + "/memberships").header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                            .andExpect(status().isUnauthorized());
                    if (!real) {
                        mvc.perform(get(root + "/memberships").with(authenticated)).andExpect(status().isForbidden());
                        mvc.perform(post(root + "/join").with(authenticated)).andExpect(status().isForbidden());
                        verifyNoInteractions(service);
                        return;
                    }
                    usingOnboarding(mvc, root, subject, service);
                    mvc.perform(get("/testmongodb").with(authenticated)).andExpect(status().isForbidden());
                    mvc.perform(post("/api/households").with(authenticated)).andExpect(status().isForbidden());
                    mvc.perform(post("/api/members").with(authenticated)).andExpect(status().isForbidden());
                    mvc.perform(get(root + "/unlisted").with(authenticated)).andExpect(status().isForbidden());
                    mvc.perform(put(root + "/memberships").with(authenticated)).andExpect(status().isForbidden());
                    verifyNoInteractions(repository);
                });
    }

    private void usingOnboarding(MockMvc mvc, String root, String subject, OnboardingService service) throws Exception {
        var authenticated = jwt().jwt(token -> token.subject(subject));
        mvc.perform(post(root + "/households").with(authenticated).contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"WG","address":"Teststrasse 1","place":"Winterthur","displayName":"Anna",
                 "email":"anna@example.com","auth0UserId":"auth0|spoofed","role":"MEMBER"}
                """)).andExpect(status().isCreated()).andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.joinCode.code").value("test-join-code"))
                .andExpect(jsonPath("$.household.joinCodeHash").doesNotExist())
                .andExpect(jsonPath("$.household.joinCodeExpiresAt").doesNotExist());
        verify(service).createHousehold(subject,
                new CreateHousehold("WG", "Teststrasse 1", "Winterthur", "Anna", "anna@example.com"));

        mvc.perform(post(root + "/join").with(authenticated).contentType(MediaType.APPLICATION_JSON).content("""
                {"joinCode":"test-join-code","displayName":"Anna","email":"anna@example.com",
                 "auth0UserId":"auth0|spoofed","role":"ADMIN","householdId":"some-other-household"}
                """)).andExpect(status().isCreated()).andExpect(jsonPath("$.joinCode").doesNotExist());
        verify(service).join(subject, new JoinHousehold("test-join-code", "Anna", "anna@example.com"));

        mvc.perform(get(root + "/memberships").with(authenticated).param("auth0UserId", "auth0|spoofed"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].memberId").value("member"));
        verify(service).memberships(subject);
        mvc.perform(post(root + "/households/household/join-code/rotate").with(authenticated))
                .andExpect(status().isOk()).andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("test-join-code"));
        verify(service).rotateJoinCode(subject, "household");
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import({HouseholdController.class, OnboardingController.class, HouseholdAccessService.class})
    static class TestMvc {
    }
}
