package ch.zhaw.roomies.config;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import ch.zhaw.roomies.controller.*;
import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.ChoreStatus;
import ch.zhaw.roomies.model.Household;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.RoomieScoreBreakdown;
import ch.zhaw.roomies.repository.*;
import ch.zhaw.roomies.service.*;
import org.springframework.data.mongodb.core.MongoTemplate;

@WebMvcTest(controllers = {
        HouseholdController.class, MemberController.class, ShoppingItemController.class,
        ChoreController.class, ChoreRotationController.class, ExpenseController.class,
        ExpenseShareController.class, MongoTestController.class, RoomieScoreController.class
}, properties = {
        "AUTH0_DOMAIN=roomies-test.invalid",
        "AUTH0_AUDIENCE=https://api.roomies.example",
        "ROOMIES_MODE=DEMO",
        "ROOMIES_DB_NAME=Roomies",
        "ROOMIES_DEMO_SUB=auth0|test-user"
})
@Import({SecurityConfiguration.class, RoomiesEnvironmentConfiguration.class, HouseholdAccessService.class,
        SecurityConfigurationTests.IdentityController.class})
class SecurityConfigurationTests {
    private static final String ISSUER = "https://roomies-test.invalid/";
    private static final String AUDIENCE = "https://api.roomies.example";
    private static final String SUBJECT = "auth0|test-user";
    private static final RSAKey SIGNING_KEY = generateKey();
    private static final RSAKey OTHER_KEY = generateKey();
    private static final HttpServer JWKS_SERVER = startJwksServer();

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private HouseholdRepository households;
    @MockitoBean
    private MemberRepository members;
    @MockitoBean
    private ShoppingItemRepository shoppingItems;
    @MockitoBean
    private ChoreRepository chores;
    @MockitoBean
    private ExpenseRepository expenses;
    @MockitoBean
    private ExpenseShareRepository shares;
    @MockitoBean
    private MemberService memberService;
    @MockitoBean
    private ShoppingItemService shoppingItemService;
    @MockitoBean
    private ChoreService choreService;
    @MockitoBean
    private ChoreRotationService rotationService;
    @MockitoBean
    private ExpenseService expenseService;
    @MockitoBean
    private ExpensePageService expensePageService;
    @MockitoBean
    private ExpenseShareService shareService;
    @MockitoBean
    private RoomieScoreService scoreService;
    @MockitoBean
    private MongoTemplate mongoTemplate;

    @Test
    void demoOwnerCannotDeactivateMembers() throws Exception {
        mvc.perform(put("/api/members/member/deactivate").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(memberService);
    }

    @DynamicPropertySource
    static void localJwks(DynamicPropertyRegistry registry) {
        // Keep production issuer/audience/algorithm configuration and its real decoder.
        // Only public key retrieval is redirected to this local test server.
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> "http://127.0.0.1:" + JWKS_SERVER.getAddress().getPort() + "/.well-known/jwks.json");
    }

    @AfterAll
    static void stopJwksServer() {
        JWKS_SERVER.stop(0);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/households", "/api/members", "/api/shopping-items", "/api/chores",
            "/api/chore-rotations?householdId=wg", "/api/expenses", "/api/expense-shares",
            "/api/chores/aggregation/status?householdId=wg",
            "/api/expense-shares/aggregation/payments?memberId=member", "/testmongodb"
    })
    void unauthenticatedReadsReturn401BeforeControllerOrDatabaseAccess(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")));
        verifyNoInteractions(households, members, shoppingItems, chores, expenses, shares,
                memberService, shoppingItemService, choreService, rotationService, expenseService, shareService, mongoTemplate);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "POST /api/households", "POST /api/members", "POST /api/shopping-items",
            "POST /api/chores", "POST /api/chore-rotations", "POST /api/expenses",
            "PUT /api/chores/chore/assign?memberId=member",
            "PUT /api/chores/chore/complete?memberId=member",
            "PUT /api/shopping-items/item/buy", "PUT /api/expense-shares/share/pay"
    })
    void unauthenticatedWritesReturn401RatherThanCsrf403(String methodAndPath) throws Exception {
        String[] parts = methodAndPath.split(" ", 2);
        mvc.perform(request(HttpMethod.valueOf(parts[0]), parts[1])
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(households, memberService, shoppingItemService, choreService,
                rotationService, expenseService, shareService);
    }

    @Test
    void malformedBearerTokenReturns401() throws Exception {
        assertRejected("not-a-jwt");
    }

    @Test
    void expiredTokenReturns401() throws Exception {
        assertRejected(sign(claims().expirationTime(Date.from(Instant.now().minusSeconds(300))).build()));
    }

    @Test
    void tokenNotYetValidReturns401() throws Exception {
        assertRejected(sign(claims().notBeforeTime(Date.from(Instant.now().plusSeconds(300))).build()));
    }

    @Test
    void incorrectIssuerReturns401EvenWithValidSignature() throws Exception {
        assertRejected(sign(claims().issuer("https://another-tenant.invalid/").build()));
    }

    @Test
    void issuerWithoutRequiredTrailingSlashReturns401() throws Exception {
        assertRejected(sign(claims().issuer("https://roomies-test.invalid").build()));
    }

    @Test
    void incorrectAudienceReturns401EvenWithValidSignature() throws Exception {
        assertRejected(sign(claims().audience("https://another-api.invalid").build()));
    }

    @Test
    void missingAudienceReturns401() throws Exception {
        assertRejected(sign(claims().audience((List<String>) null).build()));
    }

    @Test
    void wrongSignatureReturns401() throws Exception {
        assertRejected(sign(claims().build(), JWSAlgorithm.RS256, OTHER_KEY));
    }

    @Test
    void signingAlgorithmOtherThanRs256Returns401() throws Exception {
        assertRejected(sign(claims().build(), JWSAlgorithm.RS512, SIGNING_KEY));
    }

    @Test
    void unsignedTokenReturns401() throws Exception {
        assertRejected(new PlainJWT(claims().build()).serialize());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/households", "/api/members", "/api/shopping-items", "/api/chores",
            "/api/chore-rotations?householdId=wg", "/api/expenses", "/api/expense-shares",
            "/api/chores/aggregation/status?householdId=wg",
            "/api/expense-shares/aggregation/payments?memberId=member", "/testmongodb"
    })
    void validTokenFromSubjectOutsideEnvironmentReturns403BeforeDataAccess(String path) throws Exception {
        String token = sign(claims().subject("auth0|real-environment-user").build());
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
        verifyNoInteractions(households, members, shoppingItems, chores, expenses, shares,
                memberService, shoppingItemService, choreService, rotationService, expenseService, shareService, mongoTemplate);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "POST /api/households", "POST /api/members", "POST /api/shopping-items",
            "POST /api/chores", "POST /api/chore-rotations", "POST /api/expenses",
            "PUT /api/chores/chore/assign?memberId=member",
            "PUT /api/chores/chore/complete?memberId=member",
            "PUT /api/shopping-items/item/buy", "PUT /api/expense-shares/share/pay"
    })
    void unauthorizedSubjectCannotWriteEvenWithValidJwt(String methodAndPath) throws Exception {
        String[] parts = methodAndPath.split(" ", 2);
        String token = sign(claims().subject("auth0|real-environment-user").build());
        mvc.perform(request(HttpMethod.valueOf(parts[0]), parts[1])
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(households, memberService, shoppingItemService, choreService,
                rotationService, expenseService, shareService);
    }

    @Test
    void clientHeadersAndParametersCannotOverrideVerifiedSubject() throws Exception {
        String token = sign(claims().subject("auth0|not-allowed").claim("email", "allowed@example.org").build());
        mvc.perform(get("/api/households").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("X-Auth0-Subject", SUBJECT).header("X-Roomies-Mode", "DEMO")
                .param("memberId", SUBJECT).param("householdId", "wg").param("sub", SUBJECT))
                .andExpect(status().isForbidden());
        verifyNoInteractions(households);
    }

    @Test
    void missingSubjectInOtherwiseValidJwtReturns403() throws Exception {
        mvc.perform(get("/api/households").header(HttpHeaders.AUTHORIZATION,
                "Bearer " + sign(claims().subject(null).build())))
                .andExpect(status().isForbidden());
        verifyNoInteractions(households);
    }

    @Test
    void subjectMatchingIsCaseSensitive() throws Exception {
        mvc.perform(get("/api/households").header(HttpHeaders.AUTHORIZATION,
                "Bearer " + sign(claims().subject("auth0|TEST-USER").build())))
                .andExpect(status().isForbidden());
        verifyNoInteractions(households);
    }

    @Test
    void anotherSubjectCannotAccessPrivateDemo() throws Exception {
        String token = sign(claims().subject("google-oauth2|other-allowed-user").build());
        mvc.perform(get("/api/households").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
        verifyNoInteractions(households);
    }

    @Test
    void demoLeaderboardIsOnlyAvailableToConfiguredSubject() throws Exception {
        var leaderboard = get("/api/roomie-scores").param("householdId", "wg");
        mvc.perform(leaderboard).andExpect(status().isUnauthorized());
        String otherToken = sign(claims().subject("auth0|other").build());
        mvc.perform(leaderboard.header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
                .andExpect(status().isForbidden());
        verifyNoInteractions(scoreService);
        when(scoreService.getLeaderboard("wg", null)).thenReturn(List.of());
        mvc.perform(get("/api/roomie-scores").param("householdId", "wg").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
    }

    @Test
    void demoBreakdownRequiresConfiguredSubjectAndMemberFromRequestedHousehold() throws Exception {
        String path = "/api/roomie-scores/breakdown";
        Member demoMember = new Member("Anna", "anna@example.com", "wg");
        org.springframework.test.util.ReflectionTestUtils.setField(demoMember, "id", "demo-member");
        when(members.findById("demo-member")).thenReturn(Optional.of(demoMember));
        String auth = bearer();

        mvc.perform(get(path).param("householdId", "wg").param("memberId", "demo-member"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(path).param("householdId", "wg").param("memberId", "demo-member")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + sign(claims().subject("auth0|other").build())))
                .andExpect(status().isForbidden());
        mvc.perform(get(path).param("householdId", "wg").header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isBadRequest());
        mvc.perform(get(path).param("householdId", "wg").param("memberId", "unknown")
                .header(HttpHeaders.AUTHORIZATION, auth)).andExpect(status().isNotFound());
        mvc.perform(get(path).param("householdId", "other-wg").param("memberId", "demo-member")
                .header(HttpHeaders.AUTHORIZATION, auth)).andExpect(status().isForbidden());
        verifyNoInteractions(scoreService);
        when(scoreService.getBreakdown("wg", "demo-member", "2026-11")).thenReturn(
                new RoomieScoreBreakdown("wg", "demo-member", "2026-11", 0, 0, 0, 0, List.of()));
        mvc.perform(get(path).param("householdId", "wg").param("month", "2026-11").param("memberId", "demo-member")
                .header(HttpHeaders.AUTHORIZATION, auth)).andExpect(status().isOk())
                .andExpect(content().json("""
                        {"householdId":"wg","memberId":"demo-member","month":"2026-11",
                         "chorePoints":0,"shoppingPoints":0,"reliabilityPoints":0,"totalScore":0,"entries":[]}
                        """));
    }

    @Test
    void validTokenReachesExistingHouseholdControllerAndKeepsResponse() throws Exception {
        when(households.findAll()).thenReturn(List.of(new Household("WG Test", "Teststrasse 1", "Winterthur")));
        mvc.perform(get("/api/households").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        [{"name":"WG Test","address":"Teststrasse 1","place":"Winterthur"}]
                        """))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"));
        verify(households).findAll();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/members", "/api/shopping-items", "/api/chores", "/api/expenses", "/api/expense-shares",
            "/api/chore-rotations?householdId=wg", "/api/chores/aggregation/status?householdId=wg",
            "/api/expense-shares/aggregation/payments?memberId=member"
    })
    void validTokenKeepsExistingCollectionAndAggregationEndpointsAvailable(String path) throws Exception {
        when(members.findAll()).thenReturn(List.of());
        when(shoppingItems.findAll()).thenReturn(List.of());
        when(chores.findAll()).thenReturn(List.of());
        when(expenses.findAll()).thenReturn(List.of());
        when(shares.findAll()).thenReturn(List.of());
        when(rotationService.getRotations("wg")).thenReturn(Optional.of(List.of()));
        when(choreService.getStatusAggregation("wg")).thenReturn(Optional.of(List.of()));
        when(shareService.getPaymentAggregation("member")).thenReturn(Optional.of(List.of()));
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
    }

    @Test
    void expectedAudienceMayBeOneOfSeveralAudiences() throws Exception {
        when(households.findAll()).thenReturn(List.of());
        String token = sign(claims().audience(List.of("https://roomies-test.invalid/userinfo", AUDIENCE)).build());
        mvc.perform(get("/api/households").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void authenticatedPostNeedsNoCsrfTokenAndPreserves201AndBody() throws Exception {
        when(households.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        mvc.perform(post("/api/households").header(HttpHeaders.AUTHORIZATION, bearer())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"WG Test","address":"Teststrasse 1","place":"Winterthur"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(content().json("""
                        {"name":"WG Test","address":"Teststrasse 1","place":"Winterthur"}
                        """));
        verify(households).save(any(Household.class));
    }

    @Test
    void authenticatedRequestKeepsControllerValidationAndNotFoundResponses() throws Exception {
        mvc.perform(post("/api/households").header(HttpHeaders.AUTHORIZATION, bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        when(households.findById("missing")).thenReturn(Optional.empty());
        mvc.perform(get("/api/households/missing").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isNotFound());
        verify(households, never()).save(any());
    }

    @Test
    void authenticatedChoreCompletionPreservesQueryParameterAndResponse() throws Exception {
        Chore done = new Chore("Clean WC", 2, LocalDate.of(2026, 11, 30), "wg");
        done.setStatus(ChoreStatus.DONE);
        done.setCompletedAt(LocalDateTime.of(2026, 11, 30, 12, 0));
        when(choreService.completeChore("chore", "member")).thenReturn(Optional.of(done));
        mvc.perform(put("/api/chores/chore/complete").param("memberId", "member")
                .header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk()).andExpect(content().json("{\"status\":\"DONE\"}"));
        verify(choreService).completeChore("chore", "member");
    }

    @Test
    void verifiedSubjectIssuerAndAudienceAreAvailableThroughStandardPrincipal() throws Exception {
        mvc.perform(get("/api/security-test/identity").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk()).andExpect(content().json("""
                        {"sub":"auth0|test-user","name":"auth0|test-user",
                         "iss":"https://roomies-test.invalid/","aud":["https://api.roomies.example"]}
                        """));
    }

    @Test
    void validRequestDoesNotCreateSessionOrAuthenticateLaterRequest() throws Exception {
        when(households.findAll()).thenReturn(List.of());
        var result = mvc.perform(get("/api/households").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk()).andReturn();
        assertNull(result.getRequest().getSession(false));
        mvc.perform(get("/api/households")).andExpect(status().isUnauthorized());
    }

    @Test
    void csrfProtectionForRequestsWithoutBearerOutsideApiIsStillEnabled() throws Exception {
        mvc.perform(post("/security-test/non-api"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/security-test/non-api").header(HttpHeaders.AUTHORIZATION, bearer()).with(csrf()))
                .andExpect(status().isOk());
    }

    private void assertRejected(String token) throws Exception {
        mvc.perform(get("/api/households").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(households);
    }

    private String bearer() throws JOSEException {
        return "Bearer " + sign(claims().build());
    }

    private JWTClaimsSet.Builder claims() {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder().issuer(ISSUER).audience(AUDIENCE).subject(SUBJECT)
                .issueTime(Date.from(now.minusSeconds(600)))
                .notBeforeTime(Date.from(now.minusSeconds(600)))
                .expirationTime(Date.from(now.plusSeconds(600)));
    }

    private String sign(JWTClaimsSet claims) throws JOSEException {
        return sign(claims, JWSAlgorithm.RS256, SIGNING_KEY);
    }

    private String sign(JWTClaimsSet claims, JWSAlgorithm algorithm, RSAKey key) throws JOSEException {
        SignedJWT token = new SignedJWT(new JWSHeader.Builder(algorithm).keyID("test-key").build(), claims);
        token.sign(new RSASSASigner(key));
        return token.serialize();
    }

    private static RSAKey generateKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("test-key").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException("Could not generate an in-memory test key", e);
        }
    }

    private static HttpServer startJwksServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            byte[] publicKeys = new JWKSet(SIGNING_KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/.well-known/jwks.json", exchange -> {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, publicKeys.length);
                try (var response = exchange.getResponseBody()) {
                    response.write(publicKeys);
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException("Could not start the local public-key test endpoint", e);
        }
    }

    // Test-only endpoints demonstrate future access to the verified identity.
    // No identity endpoint or Member mapping is added to the application.
    @RestController
    static class IdentityController {
        @GetMapping("/api/security-test/identity")
        Map<String, Object> identity(@AuthenticationPrincipal Jwt jwt, Authentication authentication) {
            return Map.of("sub", jwt.getSubject(), "iss", jwt.getIssuer().toString(),
                    "aud", jwt.getAudience(), "name", authentication.getName());
        }

        @PostMapping("/security-test/non-api")
        Map<String, String> nonApi() {
            return Map.of("result", "ok");
        }
    }
}
