package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import com.mongodb.ClientSessionOptions;
import com.mongodb.MongoException;
import com.mongodb.client.ClientSession;
import com.mongodb.client.result.UpdateResult;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.MongoExceptionTranslator;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.convert.QueryMapper;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.model.Household;
import ch.zhaw.roomies.config.RoomiesEnvironment;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberRole;
import ch.zhaw.roomies.model.MemberStatus;
import ch.zhaw.roomies.model.OnboardingRequests.CreateHousehold;
import ch.zhaw.roomies.model.OnboardingRequests.JoinHousehold;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.MemberRepository;

class OnboardingServiceTests {
    private static final String SUBJECT = "auth0|test-user";
    private static final Instant NOW = Instant.parse("2026-11-29T10:00:00Z");
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final HouseholdJoinCodes codes = new HouseholdJoinCodes(clock, Duration.ofDays(30));
    private final HouseholdRepository households = mock(HouseholdRepository.class);
    private final MemberRepository members = mock(MemberRepository.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final HouseholdAccessService access = new HouseholdAccessService(new RoomiesEnvironment("REAL", "RoomiesReal", ""), members);
    private final OnboardingService onboarding =
            new OnboardingService(households, members, mongo, TransactionOperations.withoutTransaction(), codes, clock, access);

    @Test
    void createsHouseholdAndInitialAdminWithVerifiedSubject() {
        when(households.insert(any(Household.class))).thenAnswer(call -> {
            Household household = call.getArgument(0);
            ReflectionTestUtils.setField(household, "id", "wg");
            return household;
        });
        when(members.insert(any(Member.class))).thenAnswer(call -> withId(call.getArgument(0), "admin"));

        var created = onboarding.createHousehold(SUBJECT,
                new CreateHousehold(" WG ", "Teststrasse 1", "Winterthur", " Anna ", "anna@example.com"));

        assertEquals("wg", created.household().getId());
        assertEquals("WG", created.household().getName());
        assertEquals("admin", created.membership().memberId());
        assertEquals(MemberRole.ADMIN, created.membership().role());
        ArgumentCaptor<Member> stored = ArgumentCaptor.forClass(Member.class);
        verify(members).insert(stored.capture());
        assertEquals(SUBJECT, stored.getValue().getAuth0UserId());
        assertEquals("wg", stored.getValue().getHouseholdId());
        assertEquals("Anna", stored.getValue().getName());
        assertEquals("anna@example.com", stored.getValue().getEmail());
        assertEquals(codes.hash(created.joinCode().code()), created.household().getJoinCodeHash());
        assertNotEquals(created.joinCode().code(), created.household().getJoinCodeHash());
        assertEquals(NOW.plus(Duration.ofDays(30)), created.household().getJoinCodeExpiresAt());
    }

    @Test
    void failureInAdminInsertAbortsMongoTransaction() {
        MongoDatabaseFactory factory = mock(MongoDatabaseFactory.class);
        ClientSession session = mock(ClientSession.class);
        when(factory.getSession(any(ClientSessionOptions.class))).thenReturn(session);
        var transactional = new OnboardingService(households, members, mongo,
                new TransactionTemplate(new MongoTransactionManager(factory)), codes, clock, access);
        when(households.insert(any(Household.class))).thenReturn(household("wg"));
        when(members.insert(any(Member.class))).thenThrow(new DataAccessResourceFailureException("write failed"));

        assertThrows(DataAccessResourceFailureException.class, () -> transactional.createHousehold(SUBJECT,
                new CreateHousehold("WG", "Teststrasse 1", "Winterthur", "Anna", "anna@example.com")));
        var order = inOrder(session, households, members);
        order.verify(session).startTransaction();
        order.verify(households).insert(any(Household.class));
        order.verify(members).insert(any(Member.class));
        order.verify(session).abortTransaction();
        verify(session, never()).commitTransaction();
    }

    @Test
    void rejectsBadProfileBeforeDatabaseOperations() {
        assertStatus(HttpStatus.BAD_REQUEST, () -> onboarding.createHousehold(SUBJECT,
                new CreateHousehold(" ", "Teststrasse 1", "Winterthur", "Anna", "anna@example.com")));
        assertStatus(HttpStatus.BAD_REQUEST, () -> onboarding.join(SUBJECT, new JoinHousehold("code", "Anna", "bad-email")));
        verifyNoInteractions(households, members, mongo);
    }

    @Test
    void codesAreRandomPrintableNormalizedAndRedacted() {
        var first = codes.generate();
        var second = codes.generate();
        assertTrue(first.code().matches("[0-9a-f]{32}"));
        assertNotEquals(first.code(), second.code());
        assertTrue(codes.hash(first.code()).matches("[0-9a-f]{64}"));
        assertEquals(codes.hash(first.code()), codes.hash(" " + first.code().toUpperCase(java.util.Locale.ROOT) + " "));
        assertFalse(first.toString().contains(first.code()));
        assertFalse(joinRequest(first.code()).toString().contains(first.code()));
    }

    @Test
    void invalidOrExpiredCodeDoesNotCreateMembership() {
        String code = codes.generate().code();
        assertStatus(HttpStatus.NOT_FOUND, () -> onboarding.join(SUBJECT, joinRequest("bad-code")));
        verifyNoInteractions(mongo);

        // An expired document cannot match the strict MongoDB expiry selector, including at exactly NOW.
        when(mongo.findAndModify(any(Query.class), any(Update.class), eq(Household.class))).thenAnswer(call -> {
            Document query = call.getArgument(0, Query.class).getQueryObject();
            assertEquals(codes.hash(code), query.getString("joinCodeHash"));
            assertEquals(NOW, query.get("joinCodeExpiresAt", Document.class).get("$gt"));
            return null;
        });
        assertStatus(HttpStatus.NOT_FOUND, () -> onboarding.join(SUBJECT, joinRequest(code)));
        verifyNoInteractions(members);
    }

    @Test
    void joinsAsMemberAndSameSubjectCanJoinMultipleHouseholds() {
        var first = household("wg-one");
        var second = household("wg-two");
        when(mongo.findAndModify(any(Query.class), any(Update.class), eq(Household.class))).thenReturn(first, second);
        when(members.insert(any(Member.class))).thenAnswer(call -> {
            Member member = call.getArgument(0);
            assertEquals(SUBJECT, member.getAuth0UserId());
            assertEquals(MemberRole.MEMBER, member.getRole());
            return withId(member, "member-" + member.getHouseholdId());
        });
        var entryA = onboarding.join(SUBJECT, joinRequest(codes.generate().code())).membership();
        var entryB = onboarding.join(SUBJECT, joinRequest(codes.generate().code())).membership();
        assertEquals("wg-one", entryA.householdId());
        assertEquals("wg-two", entryB.householdId());
        assertNotEquals(entryA.memberId(), entryB.memberId());
        assertEquals(MemberRole.MEMBER, entryA.role());
        assertEquals(MemberRole.MEMBER, entryB.role());
    }

    @Test
    void existingMembershipReturnsConflictWithoutInsert() {
        stubCodeMatch();
        when(members.findByAuth0UserIdAndHouseholdId(SUBJECT, "wg")).thenReturn(Optional.of(member(MemberRole.MEMBER)));
        assertStatus(HttpStatus.CONFLICT, () -> onboarding.join(SUBJECT, joinRequest(codes.generate().code())));
        verify(members, never()).insert(any(Member.class));
    }

    @Test
    void inactiveMembershipIsHiddenFromOnboardingButStillPreventsRejoining() {
        Member inactive = member(MemberRole.MEMBER);
        ReflectionTestUtils.setField(inactive, "status", MemberStatus.INACTIVE);
        when(members.findByAuth0UserId(SUBJECT)).thenReturn(List.of(inactive));
        assertTrue(onboarding.memberships(SUBJECT).isEmpty());
        verifyNoInteractions(households);
        stubCodeMatch();
        when(members.findByAuth0UserIdAndHouseholdId(SUBJECT, "wg")).thenReturn(Optional.of(inactive));
        assertStatus(HttpStatus.CONFLICT, () -> onboarding.join(SUBJECT, joinRequest(codes.generate().code())));
        verify(members, never()).insert(any(Member.class));
    }

    @Test
    void concurrentJoinsUseDatabaseUniquenessEvenIfBothPrechecksMiss() throws Exception {
        stubCodeMatch();
        var bothChecking = new CyclicBarrier(2);
        when(members.findByAuth0UserIdAndHouseholdId(SUBJECT, "wg")).thenAnswer(call -> {
            bothChecking.await(5, TimeUnit.SECONDS);
            return Optional.empty();
        });
        AtomicReference<Member> database = new AtomicReference<>();
        when(members.insert(any(Member.class))).thenAnswer(call -> {
            Member candidate = withId(call.getArgument(0), "member");
            if (!database.compareAndSet(null, candidate)) {
                throw new DuplicateKeyException("simulated unique membership index");
            }
            return candidate;
        });
        var request = joinRequest(codes.generate().code());
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> joinStatus(request));
            var second = executor.submit(() -> joinStatus(request));
            assertEquals(List.of(201, 409), List.of(first.get(6, TimeUnit.SECONDS), second.get(6, TimeUnit.SECONDS))
                    .stream().sorted().toList());
        }
        assertEquals(SUBJECT, database.get().getAuth0UserId());
    }

    @Test
    void retriesTransientJoinConflictAndRechecksCodeAgainstRotatedHash() {
        MongoException conflict = new MongoException(112, "simulated write conflict");
        conflict.addLabel(MongoException.TRANSIENT_TRANSACTION_ERROR_LABEL);
        AtomicBoolean firstAttempt = new AtomicBoolean(true);
        when(mongo.findAndModify(any(Query.class), any(Update.class), eq(Household.class))).thenAnswer(call -> {
            if (firstAttempt.getAndSet(false)) {
                throw new DataAccessResourceFailureException("write conflict", conflict);
            }
            return null;
        });
        assertStatus(HttpStatus.NOT_FOUND, () -> onboarding.join(SUBJECT, joinRequest(codes.generate().code())));
        verify(mongo, times(2)).findAndModify(any(Query.class), any(Update.class), eq(Household.class));
        verifyNoInteractions(members);
    }

    @Test
    void listsOnlyTheCallersMembershipsFromBothHouseholds() {
        when(members.findByAuth0UserId("auth0|other")).thenReturn(List.of());
        assertTrue(onboarding.memberships("auth0|other").isEmpty());
        verifyNoInteractions(households);
        when(members.findByAuth0UserId(SUBJECT)).thenReturn(List.of(member(MemberRole.ADMIN),
                withId(Member.linkedToAuth0("Anna", "anna@example.com", "second-wg", SUBJECT, MemberRole.MEMBER), "second-member")));
        when(households.findAllById(List.of("wg", "second-wg"))).thenReturn(List.of(household("wg"), household("second-wg")));
        var list = onboarding.memberships(SUBJECT);
        assertEquals(List.of("wg", "second-wg"), list.stream().map(entry -> entry.householdId()).toList());
        assertEquals(List.of(MemberRole.ADMIN, MemberRole.MEMBER), list.stream().map(entry -> entry.role()).toList());
        verify(households).findAllById(List.of("wg", "second-wg"));
        verify(households, never()).findAll();
    }

    @Test
    void rotationReplacesHashAndExpiryAndOldCodeStopsWorking() {
        String initial = codes.generate().code();
        var activeHash = new AtomicReference<>(codes.hash(initial));
        var factory = mock(MongoDatabaseFactory.class);
        when(factory.getExceptionTranslator()).thenReturn(new MongoExceptionTranslator());
        var converter = new MongoTemplate(factory).getConverter();
        var entity = converter.getMappingContext().getRequiredPersistentEntity(Household.class);
        var mapper = new QueryMapper(converter);
        when(members.findByAuth0UserIdAndHouseholdId(SUBJECT, "wg")).thenReturn(Optional.of(member(MemberRole.ADMIN)));
        when(mongo.updateFirst(any(Query.class), any(Update.class), eq(Household.class))).thenAnswer(call -> {
            var query = call.getArgument(0, Query.class).getQueryObject();
            assertEquals(new Document("_id", "wg"), mapper.getMappedObject(query, entity));
            Document set = call.getArgument(1, Update.class).getUpdateObject().get("$set", Document.class);
            activeHash.set(set.getString("joinCodeHash"));
            assertEquals(NOW.plus(Duration.ofDays(30)), set.get("joinCodeExpiresAt"));
            return UpdateResult.acknowledged(1, 1L, null);
        });
        when(mongo.findAndModify(any(Query.class), any(Update.class), eq(Household.class))).thenAnswer(call ->
                activeHash.get().equals(call.getArgument(0, Query.class).getQueryObject().getString("joinCodeHash"))
                        ? household("wg") : null);
        when(members.insert(any(Member.class))).thenAnswer(call -> withId(call.getArgument(0), "member"));

        var newCode = onboarding.rotateJoinCode(SUBJECT, "wg");
        assertNotEquals(initial, newCode.code());
        assertEquals(codes.hash(newCode.code()), activeHash.get());
        assertStatus(HttpStatus.NOT_FOUND, () -> onboarding.join("auth0|new-user", joinRequest(initial)));
        assertEquals(MemberRole.MEMBER, onboarding.join("auth0|new-user", joinRequest(newCode.code())).membership().role());
    }

    @Test
    void memberAndOutsiderCannotRotateEvenIfAdminInAnotherHousehold() {
        when(members.findByAuth0UserIdAndHouseholdId(SUBJECT, "wg")).thenReturn(Optional.of(member(MemberRole.MEMBER)));
        when(members.findByAuth0UserIdAndHouseholdId(SUBJECT, "elsewhere")).thenReturn(Optional.of(member(MemberRole.ADMIN)));
        assertStatus(HttpStatus.FORBIDDEN, () -> onboarding.rotateJoinCode(SUBJECT, "wg"));
        assertStatus(HttpStatus.FORBIDDEN, () -> onboarding.rotateJoinCode("auth0|outsider", "wg"));
        verifyNoInteractions(mongo);
    }

    private void stubCodeMatch() {
        when(mongo.findAndModify(any(Query.class), any(Update.class), eq(Household.class))).thenReturn(household("wg"));
    }

    private int joinStatus(JoinHousehold request) {
        try {
            onboarding.join(SUBJECT, request);
            return 201;
        } catch (ResponseStatusException e) {
            return e.getStatusCode().value();
        }
    }

    private JoinHousehold joinRequest(String code) {
        return new JoinHousehold(code, "Anna", "anna@example.com");
    }

    private Household household(String id) {
        Household household = new Household("WG " + id, "Teststrasse 1", "Winterthur");
        ReflectionTestUtils.setField(household, "id", id);
        return household;
    }

    private Member member(MemberRole role) {
        return withId(Member.linkedToAuth0("Anna", "anna@example.com", "wg", SUBJECT, role), "member");
    }

    private Member withId(Member member, String id) {
        ReflectionTestUtils.setField(member, "id", id);
        return member;
    }

    private void assertStatus(HttpStatus expected, Runnable operation) {
        assertEquals(expected, assertThrows(ResponseStatusException.class, operation::run).getStatusCode());
    }
}
