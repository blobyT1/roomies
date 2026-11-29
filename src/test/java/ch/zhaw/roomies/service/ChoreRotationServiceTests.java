package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mongodb.client.result.UpdateResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionOperations;

import ch.zhaw.roomies.config.RoomiesEnvironment;
import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.ChoreRotation;
import ch.zhaw.roomies.model.ChoreRotationCreateDTO;
import ch.zhaw.roomies.model.ChoreStatus;
import ch.zhaw.roomies.model.ChoreStatusAggregationDTO;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberStatus;
import ch.zhaw.roomies.repository.ChoreRepository;
import ch.zhaw.roomies.repository.ChoreRotationRepository;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.MemberRepository;

class ChoreRotationServiceTests {
    private final ChoreRotationRepository rotations = mock(ChoreRotationRepository.class);
    private final ChoreRepository chores = mock(ChoreRepository.class);
    private final HouseholdRepository households = mock(HouseholdRepository.class);
    private final MemberRepository members = mock(MemberRepository.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final Clock clock = mock(Clock.class);
    private final MemberEligibility demoEligibility =
            new MemberEligibility(new RoomiesEnvironment("DEMO", "Roomies", ""), members, Optional.empty());
    private final Map<String, ChoreRotation> rotationDocuments = new HashMap<>();
    private final Map<String, Chore> choreDocuments = new HashMap<>();
    private ChoreRotationService service;
    private ChoreService choreService;
    private LocalDateTime now;
    private RuntimeException nextRotationSaveFailure;

    @BeforeEach
    void setUp() {
        setTime("2026-11-22T12:00:00"); // Sunday, Zurich.
        when(clock.getZone()).thenReturn(ZoneId.of("Europe/Zurich"));
        when(clock.instant()).thenAnswer(invocation -> now.atZone(clock.getZone()).toInstant());
        service = new ChoreRotationService(rotations, chores, households, members, mongo, clock, demoEligibility);
        choreService = new ChoreService(chores, households, members, service, demoEligibility, clock);
        when(households.existsById("wg")).thenReturn(true);
        for (String id : List.of("anna", "luca", "max", "sarah")) {
            when(members.findById(id)).thenReturn(Optional.of(new Member(id, id + "@example.org", "wg")));
        }

        // Detached snapshots emulate repository reads; version checks emulate MongoDB CAS.
        // These tests do not connect to MongoDB or verify its driver's atomicity.
        when(rotations.save(any())).thenAnswer(invocation -> {
            if (nextRotationSaveFailure != null) {
                RuntimeException failure = nextRotationSaveFailure;
                nextRotationSaveFailure = null;
                throw failure;
            }
            ChoreRotation incoming = copy(invocation.getArgument(0, ChoreRotation.class));
            if (incoming.getId() == null) {
                ReflectionTestUtils.setField(incoming, "id", "plan-" + (rotationDocuments.size() + 1));
            }
            ChoreRotation stored = rotationDocuments.get(incoming.getId());
            if (stored != null && !stored.getVersion().equals(incoming.getVersion())) {
                throw new OptimisticLockingFailureException("Concurrent update");
            }
            ReflectionTestUtils.setField(incoming, "version", stored == null ? 0L : stored.getVersion() + 1);
            rotationDocuments.put(incoming.getId(), copy(incoming));
            return incoming;
        });
        when(rotations.findById(anyString())).thenAnswer(invocation ->
                Optional.ofNullable(rotationDocuments.get(invocation.getArgument(0))).map(this::copy));
        when(rotations.findByActiveTrueAndNextDueDateLessThanEqual(any())).thenAnswer(invocation -> {
            LocalDate today = invocation.getArgument(0);
            return rotationDocuments.values().stream().filter(r -> r.isActive() && !r.getNextDueDate().isAfter(today))
                    .map(this::copy).toList();
        });
        when(chores.findById(anyString())).thenAnswer(invocation ->
                Optional.ofNullable(choreDocuments.get(invocation.getArgument(0))).map(this::copy));
        when(chores.insert(any(Chore.class))).thenAnswer(invocation -> {
            Chore chore = invocation.getArgument(0);
            if (choreDocuments.containsKey(chore.getId())) {
                throw new DuplicateKeyException("Existing occurrence");
            }
            choreDocuments.put(chore.getId(), copy(chore));
            return chore;
        });
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Chore.class)))
                .thenAnswer(invocation -> {
                    Query query = invocation.getArgument(0);
                    Chore stored = choreDocuments.get(query.getQueryObject().getString("_id"));
                    if (stored == null || stored.getStatus() != ChoreStatus.ASSIGNED) {
                        return null;
                    }
                    Update update = invocation.getArgument(1);
                    org.bson.Document fields = (org.bson.Document) update.getUpdateObject().get("$set");
                    stored.setStatus((ChoreStatus) fields.get("status"));
                    stored.setCompletedAt((LocalDateTime) fields.get("completedAt"));
                    return copy(stored);
                });
    }

    @Test
    void creationPreservesOrderAndOptionalNotesAndDoesNotCreateEarly() {
        ChoreRotation rotation = service.createRotation(request()).orElseThrow();
        assertEquals(List.of("anna", "luca", "max", "sarah"), rotation.getOrderedMemberIds());
        assertEquals("", rotation.getNotes());
        assertEquals(LocalDate.of(2026, 11, 23), rotation.getNextDueDate());
        assertEquals(0, rotation.getNextMemberIndex());
        assertTrue(rotation.isActive());
        assertNull(rotation.getCurrentChoreId());
        assertTrue(choreDocuments.isEmpty());
        service.processDueRotations();
        assertTrue(choreDocuments.isEmpty());
    }

    @Test
    void creationOnDueDayAssignsFirstMemberImmediatelyWithRotationValues() {
        setTime("2026-11-23T00:01:00");
        ChoreRotationCreateDTO dto = request();
        ReflectionTestUtils.setField(dto, "notes", "Use the blue cloth.");
        ChoreRotation rotation = service.createRotation(dto).orElseThrow();
        Chore first = choreDocuments.get(rotation.getCurrentChoreId());
        assertEquals("anna", first.getAssignedMemberId());
        assertEquals(ChoreStatus.ASSIGNED, first.getStatus());
        assertEquals(rotation.getId(), first.getRotationId());
        assertEquals("Clean WC", first.getTitle());
        assertEquals(3, first.getPoints());
        assertEquals("Use the blue cloth.", first.getNotes());
        assertEquals("wg", first.getHouseholdId());
        assertEquals(LocalDate.of(2026, 11, 23), first.getDeadline());
        assertNull(first.getCompletedAt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"title-null", "title-blank", "points-null", "points-zero", "points-negative", "points-unlisted",
            "household-null", "household-blank", "weekday", "members-null", "members-empty", "one-member",
            "duplicate-member", "blank-member", "null-member"})
    void rejectsInvalidCreationBeforeSaving(String invalid) {
        ChoreRotationCreateDTO dto = request();
        switch (invalid) {
            case "title-null" -> ReflectionTestUtils.setField(dto, "title", null);
            case "title-blank" -> ReflectionTestUtils.setField(dto, "title", " ");
            case "points-null" -> ReflectionTestUtils.setField(dto, "points", null);
            case "points-zero" -> ReflectionTestUtils.setField(dto, "points", 0);
            case "points-negative" -> ReflectionTestUtils.setField(dto, "points", -1);
            case "points-unlisted" -> ReflectionTestUtils.setField(dto, "points", 2);
            case "household-null" -> ReflectionTestUtils.setField(dto, "householdId", null);
            case "household-blank" -> ReflectionTestUtils.setField(dto, "householdId", " ");
            case "weekday" -> ReflectionTestUtils.setField(dto, "weekday", null);
            case "members-null" -> ReflectionTestUtils.setField(dto, "memberIds", null);
            case "members-empty" -> ReflectionTestUtils.setField(dto, "memberIds", List.of());
            case "one-member" -> ReflectionTestUtils.setField(dto, "memberIds", List.of("anna"));
            case "duplicate-member" -> ReflectionTestUtils.setField(dto, "memberIds", List.of("anna", "anna"));
            case "blank-member" -> ReflectionTestUtils.setField(dto, "memberIds", List.of("anna", " "));
            case "null-member" -> ReflectionTestUtils.setField(dto, "memberIds", java.util.Arrays.asList("anna", null));
        }
        assertThrows(IllegalArgumentException.class, () -> service.createRotation(dto));
        verify(rotations, never()).save(any());
        verify(chores, never()).insert(any(Chore.class));
    }

    @Test
    void rejectsMissingHouseholdMissingMemberAndMemberFromAnotherHousehold() {
        when(households.existsById("wg")).thenReturn(false);
        assertTrue(service.createRotation(request()).isEmpty());
        when(households.existsById("wg")).thenReturn(true);
        when(members.findById("luca")).thenReturn(Optional.empty());
        assertTrue(service.createRotation(request()).isEmpty());
        when(members.findById("luca")).thenReturn(Optional.of(new Member("Luca", "l@example.org", "other-wg")));
        assertThrows(IllegalArgumentException.class, () -> service.createRotation(request()));
        verify(rotations, never()).save(any());
    }

    @Test
    void nullNotesAreNormalizedAndListingIsLimitedToRequestedHousehold() {
        ChoreRotationCreateDTO dto = request();
        ReflectionTestUtils.setField(dto, "notes", null);
        ChoreRotation rotation = service.createRotation(dto).orElseThrow();
        assertEquals("", rotation.getNotes());
        when(rotations.findByHouseholdId("wg")).thenReturn(List.of(rotation));
        assertEquals(List.of(rotation), service.getRotations("wg").orElseThrow());
        assertTrue(service.getRotations("missing").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.getRotations(null));
        assertThrows(IllegalArgumentException.class, () -> service.getRotations(" "));
        verify(rotations).findByHouseholdId("wg");
        verify(rotations, never()).findAll();
    }

    @ParameterizedTest
    @CsvSource({"2026-11-23, 2026-11-30", "2026-11-24, 2026-11-30", "2026-11-25, 2026-11-30",
            "2026-11-29, 2026-11-30", "2026-12-16, 2026-12-21", "2026-12-31, 2027-01-04",
            "2027-03-28, 2027-03-29", "2027-10-31, 2027-11-01"})
    void nextMondayIsStrictlyAfterActualCompletion(String completion, String expected) {
        assertEquals(LocalDate.parse(expected), ChoreRotationService.nextDueDateAfterCompletion(
                DayOfWeek.MONDAY, LocalDate.parse(completion)));
    }

    @Test
    void everyConfiguredWeekdayIsUsedForFirstDateAndCompletion() {
        LocalDate sunday = now.toLocalDate();
        for (DayOfWeek weekday : DayOfWeek.values()) {
            ChoreRotationCreateDTO dto = request();
            ReflectionTestUtils.setField(dto, "weekday", weekday);
            ChoreRotation rotation = service.createRotation(dto).orElseThrow();
            assertEquals(weekday, rotation.getNextDueDate().getDayOfWeek());
            assertFalse(rotation.getNextDueDate().isBefore(sunday));
            assertTrue(rotation.getNextDueDate().isBefore(sunday.plusWeeks(1)));
            assertEquals(rotation.getNextDueDate().plusWeeks(1),
                    ChoreRotationService.nextDueDateAfterCompletion(weekday, rotation.getNextDueDate()));
        }
    }

    @Test
    void advancesInOrderAndWrapsAroundWithoutChangingHistoryOrCreatingEarly() {
        ChoreRotation rotation = service.createRotation(request()).orElseThrow();
        List<Chore> history = new ArrayList<>();
        for (int occurrence = 0; occurrence < 6; occurrence++) {
            rotation = rotationDocuments.get(rotation.getId());
            setTime(rotation.getNextDueDate() + "T10:00:00");
            service.processDueRotations();
            rotation = rotationDocuments.get(rotation.getId());
            String expectedMember = List.of("anna", "luca", "max", "sarah").get(occurrence % 4);
            Chore current = choreDocuments.get(rotation.getCurrentChoreId());
            assertEquals(expectedMember, current.getAssignedMemberId());
            Chore done = choreService.completeChore(current.getId(), expectedMember).orElseThrow();
            assertEquals(ChoreStatus.DONE, done.getStatus());
            assertEquals(now, done.getCompletedAt());
            history.add(copy(done));
            ChoreRotation next = rotationDocuments.get(rotation.getId());
            assertNull(next.getCurrentChoreId());
            assertEquals((occurrence + 1) % 4, next.getNextMemberIndex());
            assertEquals(now.toLocalDate().plusWeeks(1), next.getNextDueDate());
            service.processDueRotations();
            assertEquals(occurrence + 1, choreDocuments.size());
        }
        for (Chore original : history) {
            Chore stored = choreDocuments.get(original.getId());
            assertEquals(original.getAssignedMemberId(), stored.getAssignedMemberId());
            assertEquals(original.getCompletedAt(), stored.getCompletedAt());
        }
    }

    @Test
    void unfinishedOccurrenceBlocksRotationEvenWeeksLaterThenUsesLateCompletionDate() {
        setTime("2026-11-23T10:00:00");
        ChoreRotation rotation = service.createRotation(request()).orElseThrow();
        String firstId = rotation.getCurrentChoreId();
        setTime("2026-12-16T18:00:00"); // Several weeks late, Wednesday.
        service.processDueRotations();
        service.processDueRotations();
        assertEquals(1, choreDocuments.size());
        assertEquals(firstId, rotationDocuments.get(rotation.getId()).getCurrentChoreId());
        choreService.completeChore(firstId, "anna").orElseThrow();
        ChoreRotation next = rotationDocuments.get(rotation.getId());
        assertEquals(LocalDate.of(2026, 12, 21), next.getNextDueDate());
        assertEquals(1, next.getNextMemberIndex());
        service.processDueRotations();
        assertEquals(1, choreDocuments.size());
    }

    @Test
    void repeatedSchedulerExecutionsAndRestartCreateOnlyOneLatestDueOccurrence() {
        ChoreRotation rotation = service.createRotation(request()).orElseThrow();
        setTime("2026-12-16T12:00:00");
        service.processDueRotations();
        new ChoreRotationService(rotations, chores, households, members, mongo, clock, demoEligibility).processDueRotations();
        service.processDueRotations();
        ChoreRotation current = rotationDocuments.get(rotation.getId());
        assertEquals(LocalDate.of(2026, 12, 14), current.getNextDueDate());
        assertEquals(1, choreDocuments.size());
        assertEquals("anna", choreDocuments.get(current.getCurrentChoreId()).getAssignedMemberId());
        verify(chores, times(1)).insert(any(Chore.class));
    }

    @Test
    void interruptedClaimIsRecoveredWithoutCreatingAnotherOccurrence() {
        ChoreRotation rotation = service.createRotation(request()).orElseThrow();
        ChoreRotation claimed = copy(rotation);
        claimed.setCurrentChoreId("rotation:" + rotation.getId() + ":" + rotation.getNextDueDate());
        rotations.save(claimed); // Simulate a crash after claiming, before inserting.
        setTime("2026-11-25T10:00:00");
        service.processDueRotations();
        service.processDueRotations();
        assertEquals(1, choreDocuments.size());
        assertEquals(LocalDate.of(2026, 11, 23), choreDocuments.get(claimed.getCurrentChoreId()).getDeadline());
    }

    @Test
    void interruptedCompletionIsRecoveredAndDoesNotAdvanceTwice() {
        setTime("2026-11-23T10:00:00");
        ChoreRotation rotation = service.createRotation(request()).orElseThrow();
        nextRotationSaveFailure = new IllegalStateException("Simulated database interruption");
        assertThrows(IllegalStateException.class, () -> choreService.completeChore(rotation.getCurrentChoreId(), "anna"));
        assertEquals(ChoreStatus.DONE, choreDocuments.get(rotation.getCurrentChoreId()).getStatus());
        service.processDueRotations();
        service.processDueRotations();
        assertEquals(1, rotationDocuments.get(rotation.getId()).getNextMemberIndex());
        assertNull(rotationDocuments.get(rotation.getId()).getCurrentChoreId());
        assertEquals(LocalDate.of(2026, 11, 30), rotationDocuments.get(rotation.getId()).getNextDueDate());
        assertEquals(1, choreDocuments.size());
    }

    @Test
    void concurrentClaimLosesVersionCheckBeforeInserting() {
        service.createRotation(request()).orElseThrow();
        setTime("2026-11-23T10:00:00");
        nextRotationSaveFailure = new OptimisticLockingFailureException("Another scheduler claimed the plan");
        service.processDueRotations();
        assertTrue(choreDocuments.isEmpty());
        service.processDueRotations();
        assertEquals(1, choreDocuments.size());
    }

    @Test
    void concurrentInsertLoadsWinnerWithoutOverwritingItsCompletedHistory() {
        service.createRotation(request()).orElseThrow();
        setTime("2026-11-23T10:00:00");
        doAnswer(invocation -> {
            Chore winner = copy(invocation.getArgument(0, Chore.class));
            winner.setStatus(ChoreStatus.DONE);
            winner.setCompletedAt(now.minusMinutes(1));
            choreDocuments.put(winner.getId(), winner);
            throw new DuplicateKeyException("Concurrent insert already won");
        }).when(chores).insert(any(Chore.class));
        service.processDueRotations();
        service.processDueRotations();
        assertEquals(1, choreDocuments.size());
        Chore winner = choreDocuments.values().iterator().next();
        assertEquals(ChoreStatus.DONE, winner.getStatus());
        assertEquals(now.minusMinutes(1), winner.getCompletedAt());
        verify(chores, never()).save(any());
    }

    @Test
    void completionRacingAfterAnotherCompletionCannotOverwriteTimestampOrAdvanceAgain() {
        setTime("2026-11-23T10:00:00");
        ChoreRotation rotation = service.createRotation(request()).orElseThrow();
        Chore staleRead = copy(choreDocuments.get(rotation.getCurrentChoreId()));
        Chore done = service.completeOccurrence(staleRead);
        setTime("2026-11-23T11:00:00");
        assertThrows(IllegalArgumentException.class, () -> service.completeOccurrence(staleRead));
        assertEquals(done.getCompletedAt(), choreDocuments.get(done.getId()).getCompletedAt());
        assertEquals(1, rotationDocuments.get(rotation.getId()).getNextMemberIndex());
    }

    @Test
    void wrongMemberAndWrongHouseholdCannotCompleteRecurringChore() {
        setTime("2026-11-23T10:00:00");
        ChoreRotation rotation = service.createRotation(request()).orElseThrow();
        assertThrows(IllegalArgumentException.class, () -> choreService.completeChore(rotation.getCurrentChoreId(), "luca"));
        when(members.findById("anna")).thenReturn(Optional.of(new Member("Anna", "a@example.org", "other-wg")));
        assertThrows(IllegalArgumentException.class, () -> choreService.completeChore(rotation.getCurrentChoreId(), "anna"));
        verifyNoInteractions(mongo);
        assertEquals(ChoreStatus.ASSIGNED, choreDocuments.get(rotation.getCurrentChoreId()).getStatus());
    }

    @Test
    void oneTimeCreateAssignCompleteAndExistingAggregationStillUseOriginalPath() {
        when(chores.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        Chore ordinary = choreService.createChore("Vacuum", 1, now.toLocalDate(), "wg", null).orElseThrow();
        ReflectionTestUtils.setField(ordinary, "id", "ordinary");
        when(chores.findById("ordinary")).thenReturn(Optional.of(ordinary));
        assertNull(ordinary.getRotationId());
        assertEquals("", ordinary.getNotes());
        choreService.assignChore("ordinary", "anna").orElseThrow();
        choreService.completeChore("ordinary", "anna").orElseThrow();
        assertEquals(ChoreStatus.DONE, ordinary.getStatus());
        assertEquals(now, ordinary.getCompletedAt());
        assertThrows(IllegalArgumentException.class, () -> choreService.completeChore("ordinary", "anna"));
        List<ChoreStatusAggregationDTO> aggregation = List.of(new ChoreStatusAggregationDTO());
        when(chores.aggregateStatusByHouseholdId("wg")).thenReturn(aggregation);
        assertSame(aggregation, choreService.getStatusAggregation("wg").orElseThrow());
        verifyNoInteractions(mongo);
        verify(rotations, never()).save(any());
    }

    private void setTime(String localTime) {
        now = LocalDateTime.parse(localTime);
    }

    @Test
    void reassignsCurrentChoreThenSkipsInactiveMembersInFutureWeeksWithoutDuplicateOccurrences() {
        Map<String, Member> roster = useRealEligibility();
        setTime("2026-11-23T10:00:00");
        ChoreRotation plan = service.createRotation(request()).orElseThrow();
        Chore initial = copy(choreDocuments.get(plan.getCurrentChoreId()));
        deactivate(roster.get("anna"));
        deactivate(roster.get("luca"));
        service.handleInactiveMember("wg", "anna");

        Chore same = choreDocuments.get(initial.getId());
        assertEquals(List.of("anna", "luca", "max", "sarah"), rotationDocuments.get(plan.getId()).getOrderedMemberIds());
        assertEquals(2, rotationDocuments.get(plan.getId()).getNextMemberIndex());
        assertEquals("max", same.getAssignedMemberId());
        assertEquals(initial.getDeadline(), same.getDeadline());
        assertEquals(initial.getTitle(), same.getTitle());
        assertEquals(ChoreStatus.ASSIGNED, same.getStatus());
        assertEquals(1, choreDocuments.size());
        service.processDueRotations();
        assertEquals(1, choreDocuments.size());

        choreService.completeChore(same.getId(), "max").orElseThrow();
        assertEquals(3, rotationDocuments.get(plan.getId()).getNextMemberIndex());
        assertEquals(LocalDate.of(2026, 11, 30), rotationDocuments.get(plan.getId()).getNextDueDate());
        setTime("2026-11-30T10:00:00");
        service.processDueRotations();
        service.processDueRotations();
        ChoreRotation next = rotationDocuments.get(plan.getId());
        assertEquals("sarah", choreDocuments.get(next.getCurrentChoreId()).getAssignedMemberId());
        choreService.completeChore(next.getCurrentChoreId(), "sarah").orElseThrow();
        assertEquals(2, rotationDocuments.get(plan.getId()).getNextMemberIndex());
        assertEquals(ChoreStatus.DONE, choreDocuments.get(initial.getId()).getStatus());
        assertEquals("max", choreDocuments.get(initial.getId()).getAssignedMemberId());
        assertEquals(2, choreDocuments.size());
    }

    @Test
    void rotationPausesWithSameOpenChoreIfNobodyRemainsEligible() {
        Map<String, Member> roster = useRealEligibility();
        setTime("2026-11-23T10:00:00");
        ChoreRotation plan = service.createRotation(request()).orElseThrow();
        for (Member member : roster.values()) {
            deactivate(member);
        }
        service.handleInactiveMember("wg", "anna");
        Chore current = choreDocuments.get(plan.getCurrentChoreId());
        assertEquals(ChoreStatus.OPEN, current.getStatus());
        assertNull(current.getAssignedMemberId());
        assertEquals(plan.getNextDueDate(), current.getDeadline());
        assertFalse(rotationDocuments.get(plan.getId()).isActive());
        assertEquals(plan.getCurrentChoreId(), rotationDocuments.get(plan.getId()).getCurrentChoreId());
        setTime("2026-12-07T10:00:00");
        service.processDueRotations();
        assertEquals(1, choreDocuments.size());
    }

    @Test
    void schedulerSkipsInactiveMemberAtClaimAndDoesNotAlterCompletedHistory() {
        Map<String, Member> roster = useRealEligibility();
        ChoreRotation plan = service.createRotation(request()).orElseThrow();
        deactivate(roster.get("anna"));
        setTime("2026-11-23T10:00:00");
        service.processDueRotations();
        Chore original = choreDocuments.get(rotationDocuments.get(plan.getId()).getCurrentChoreId());
        assertEquals("luca", original.getAssignedMemberId());
        choreService.completeChore(original.getId(), "luca").orElseThrow();
        LocalDateTime completedAt = original.getCompletedAt();
        deactivate(roster.get("luca"));
        service.handleInactiveMember("wg", "luca");
        assertEquals(ChoreStatus.DONE, original.getStatus());
        assertEquals("luca", original.getAssignedMemberId());
        assertNotNull(completedAt);
        assertEquals(completedAt, original.getCompletedAt());
        verify(mongo, never()).updateFirst(any(Query.class), any(Update.class), eq(Chore.class));
    }

    @Test
    void cannotCreateRotationWithAnInactiveMember() {
        Map<String, Member> roster = useRealEligibility();
        deactivate(roster.get("luca"));
        assertThrows(IllegalArgumentException.class, () -> service.createRotation(request()));
        verify(rotations, never()).save(any(ChoreRotation.class));
        verify(chores, never()).insert(any(Chore.class));
    }

    private Map<String, Member> useRealEligibility() {
        Map<String, Member> roster = new HashMap<>();
        for (String id : List.of("anna", "luca", "max", "sarah")) {
            Member member = new Member(id, id + "@example.org", "wg");
            ReflectionTestUtils.setField(member, "id", id);
            roster.put(id, member);
            when(members.findById(id)).thenReturn(Optional.of(member));
            when(members.touchActiveMember(id)).thenAnswer(call -> member.isActive() ? 1L : 0L);
        }
        when(members.findAllById(any())).thenAnswer(call -> {
            List<Member> result = new ArrayList<>();
            for (String id : call.<Iterable<String>>getArgument(0)) {
                result.add(roster.get(id));
            }
            return result;
        });
        when(rotations.findActivePlansForMember(eq("wg"), anyString())).thenAnswer(call ->
                rotationDocuments.values().stream()
                        .filter(plan -> plan.isActive() && plan.getOrderedMemberIds().contains(call.<String>getArgument(1)))
                        .map(this::copy).toList());
        when(mongo.updateFirst(any(Query.class), any(Update.class), eq(Chore.class))).thenAnswer(call -> {
            var query = call.getArgument(0, Query.class).getQueryObject();
            var operations = call.getArgument(1, Update.class).getUpdateObject();
            Chore chore = choreDocuments.get(query.getString("_id"));
            assertEquals(chore.getRotationId(), query.getString("rotationId"));
            assertEquals(ChoreStatus.ASSIGNED, query.get("status"));
            assertEquals(chore.getAssignedMemberId(), query.getString("assignedMemberId"));
            var changes = operations.get("$set", org.bson.Document.class);
            if (changes.containsKey("status")) {
                chore.setStatus(changes.get("status", ChoreStatus.class));
                assertTrue(operations.get("$unset", org.bson.Document.class).containsKey("assignedMemberId"));
                chore.setAssignedMemberId(null);
            } else {
                chore.setAssignedMemberId(changes.getString("assignedMemberId"));
            }
            return UpdateResult.acknowledged(1, 1L, null);
        });
        var eligibility = new MemberEligibility(new RoomiesEnvironment("REAL", "RoomiesReal", ""), members,
                Optional.of(TransactionOperations.withoutTransaction()));
        service = new ChoreRotationService(rotations, chores, households, members, mongo, clock, eligibility);
        choreService = new ChoreService(chores, households, members, service, eligibility, clock);
        return roster;
    }

    private void deactivate(Member member) {
        ReflectionTestUtils.setField(member, "status", MemberStatus.INACTIVE);
    }

    private ChoreRotationCreateDTO request() {
        ChoreRotationCreateDTO dto = new ChoreRotationCreateDTO();
        ReflectionTestUtils.setField(dto, "title", "Clean WC");
        ReflectionTestUtils.setField(dto, "points", 3);
        ReflectionTestUtils.setField(dto, "householdId", "wg");
        ReflectionTestUtils.setField(dto, "weekday", DayOfWeek.MONDAY);
        ReflectionTestUtils.setField(dto, "memberIds", List.of("anna", "luca", "max", "sarah"));
        return dto;
    }

    private ChoreRotation copy(ChoreRotation original) {
        ChoreRotation copy = new ChoreRotation(original.getHouseholdId(), original.getTitle(), original.getPoints(),
                original.getWeekday(), List.copyOf(original.getOrderedMemberIds()), original.getNextDueDate());
        ReflectionTestUtils.setField(copy, "id", original.getId());
        ReflectionTestUtils.setField(copy, "version", original.getVersion());
        copy.setNotes(original.getNotes());
        copy.setNextMemberIndex(original.getNextMemberIndex());
        copy.setCurrentChoreId(original.getCurrentChoreId());
        if (!original.isActive()) {
            copy.pause();
        }
        return copy;
    }

    private Chore copy(Chore original) {
        return new Chore(original.getId(), original.getTitle(), original.getPoints(), original.getDeadline(),
                original.getNotes(), original.getStatus(), original.getHouseholdId(), original.getAssignedMemberId(),
                original.getCompletedAt(), original.getRotationId());
    }
}
