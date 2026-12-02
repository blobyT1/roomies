package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.util.ReflectionTestUtils.setField;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionOperations;

import ch.zhaw.roomies.config.RoomiesEnvironment;
import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.ChoreStatus;
import ch.zhaw.roomies.model.ChoreStatusAggregationDTO;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberStatus;
import ch.zhaw.roomies.repository.ChoreRepository;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.MemberRepository;

@ExtendWith(MockitoExtension.class)
class ChoreServiceTests {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-25T08:15:00Z"), ZoneId.of("Europe/Zurich"));
    private static final LocalDate DEADLINE = LocalDate.of(2026, 10, 27);

    @Mock private ChoreRepository chores;
    @Mock private HouseholdRepository households;
    @Mock private MemberRepository members;
    @Mock private ChoreRotationService rotations;
    private ChoreService service;

    @BeforeEach
    void setUp() {
        var eligibility = new MemberEligibility(new RoomiesEnvironment("REAL", "RoomiesReal", ""), members,
                Optional.of(TransactionOperations.withoutTransaction()));
        service = new ChoreService(chores, households, members, rotations, eligibility, CLOCK);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 3, 5, 10, 15})
    void createChoreSavesAnOpenChoreWithAnAllowedPointValue(int points) {
        when(households.existsById("wg")).thenReturn(true);
        when(chores.save(any(Chore.class))).thenAnswer(call -> call.getArgument(0));

        Chore created = service.createChore("Clean kitchen", points, DEADLINE, "wg", null).orElseThrow();

        assertEquals("Clean kitchen", created.getTitle());
        assertEquals(points, created.getPoints());
        assertEquals(DEADLINE, created.getDeadline());
        assertEquals("wg", created.getHouseholdId());
        assertEquals(ChoreStatus.OPEN, created.getStatus());
        assertEquals("", created.getNotes());
        assertNull(created.getRotationId());
        verify(chores).save(created);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {-1, 0, 2, 11, 16})
    void createChoreRejectsMissingAndUnsupportedPoints(Integer points) {
        assertThrows(IllegalArgumentException.class,
                () -> service.createChore("Clean kitchen", points, DEADLINE, "wg", null));
        verifyNoInteractions(households, chores);
    }

    @ParameterizedTest
    @CsvSource(value = {"NULL, 2026-10-27, wg", "' ', 2026-10-27, wg", "Clean kitchen, NULL, wg",
            "Clean kitchen, 2026-10-27, NULL", "Clean kitchen, 2026-10-27, ' '"}, nullValues = "NULL")
    void createChoreRejectsMissingRequiredFields(String title, LocalDate deadline, String householdId) {
        assertThrows(IllegalArgumentException.class,
                () -> service.createChore(title, 3, deadline, householdId, null));
        verifyNoInteractions(households, chores);
    }

    @Test
    void assignChoreSavesTheEligibleAssigneeAndAssignedStatus() {
        Chore chore = storedChore(ChoreStatus.OPEN, null, null, null);
        loadMember("anna", "wg", MemberStatus.ACTIVE);
        when(members.touchActiveMember("anna")).thenReturn(1L);
        when(chores.save(chore)).thenReturn(chore);

        Chore assigned = service.assignChore(chore.getId(), "anna").orElseThrow();

        assertEquals("anna", assigned.getAssignedMemberId());
        assertEquals(ChoreStatus.ASSIGNED, assigned.getStatus());
        assertNull(assigned.getCompletedAt());
        var writes = inOrder(members, chores);
        writes.verify(members).touchActiveMember("anna");
        writes.verify(chores).save(chore);
    }

    @ParameterizedTest
    @CsvSource({"other-wg, ACTIVE", "wg, INACTIVE"})
    void assignChoreRejectsForeignOrInactiveMember(String householdId, MemberStatus status) {
        Chore chore = storedChore(ChoreStatus.OPEN, null, null, null);
        loadMember("anna", householdId, status);

        assertThrows(IllegalArgumentException.class, () -> service.assignChore(chore.getId(), "anna"));

        assertEquals(ChoreStatus.OPEN, chore.getStatus());
        assertNull(chore.getAssignedMemberId());
        verify(chores, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = ChoreStatus.class, names = {"ASSIGNED", "DONE"})
    void assignChoreRejectsAChoreThatIsNotOpen(ChoreStatus status) {
        Chore chore = storedChore(status, "anna", null, null);
        loadMember("luca", "wg", MemberStatus.ACTIVE);

        assertThrows(IllegalArgumentException.class, () -> service.assignChore(chore.getId(), "luca"));

        assertEquals("anna", chore.getAssignedMemberId());
        verify(chores, never()).save(any());
    }

    @Test
    void assignChoreLeavesAnOpenRecurringOccurrenceToItsRotation() {
        Chore chore = storedChore(ChoreStatus.OPEN, null, null, "rotation-1");
        loadMember("anna", "wg", MemberStatus.ACTIVE);

        assertThrows(IllegalArgumentException.class, () -> service.assignChore(chore.getId(), "anna"));

        verify(members, never()).touchActiveMember(anyString());
        verify(chores, never()).save(any());
    }

    @Test
    void completeChoreSavesDoneStatusAndZurichTimestamp() {
        Chore chore = storedChore(ChoreStatus.ASSIGNED, "anna", null, null);
        loadMember("anna", "wg", MemberStatus.ACTIVE);
        when(members.touchActiveMember("anna")).thenReturn(1L);
        when(chores.save(chore)).thenReturn(chore);

        Chore completed = service.completeChore(chore.getId(), "anna").orElseThrow();

        assertEquals(ChoreStatus.DONE, completed.getStatus());
        assertEquals(LocalDateTime.of(2026, 10, 25, 9, 15), completed.getCompletedAt());
        verify(chores).save(chore);
        verifyNoInteractions(rotations);
    }

    @Test
    void completeChoreDelegatesAnAssignedOccurrenceToItsRotationService() {
        Chore occurrence = storedChore(ChoreStatus.ASSIGNED, "anna", null, "rotation-1");
        loadMember("anna", "wg", MemberStatus.ACTIVE);
        when(members.touchActiveMember("anna")).thenReturn(1L);
        Chore completed = new Chore(occurrence.getId(), occurrence.getTitle(), occurrence.getPoints(), DEADLINE, "",
                ChoreStatus.DONE, "wg", "anna", LocalDateTime.now(CLOCK), occurrence.getRotationId());
        when(rotations.completeOccurrence(occurrence)).thenReturn(completed);

        assertSame(completed, service.completeChore(occurrence.getId(), "anna").orElseThrow());

        verify(chores, never()).save(any());
    }

    @Test
    void completeChoreRejectsAnotherMemberInTheSameHousehold() {
        Chore chore = storedChore(ChoreStatus.ASSIGNED, "anna", null, null);
        loadMember("luca", "wg", MemberStatus.ACTIVE);

        assertThrows(IllegalArgumentException.class, () -> service.completeChore(chore.getId(), "luca"));

        assertNull(chore.getCompletedAt());
        verify(chores, never()).save(any());
    }

    @Test
    void completeChoreRejectsAnOpenChore() {
        Chore chore = storedChore(ChoreStatus.OPEN, null, null, null);
        loadMember("anna", "wg", MemberStatus.ACTIVE);

        assertThrows(IllegalArgumentException.class, () -> service.completeChore(chore.getId(), "anna"));

        verify(chores, never()).save(any());
    }

    @Test
    void completeChorePreservesTheTimestampOnARepeatedAttempt() {
        LocalDateTime previous = LocalDateTime.of(2026, 10, 24, 19, 0);
        Chore chore = storedChore(ChoreStatus.DONE, "anna", previous, null);
        loadMember("anna", "wg", MemberStatus.ACTIVE);

        assertThrows(IllegalArgumentException.class, () -> service.completeChore(chore.getId(), "anna"));

        assertEquals(previous, chore.getCompletedAt());
        verify(chores, never()).save(any());
    }

    @Test
    void statusAggregationReturnsTheRequestedHouseholdsCounts() {
        var counts = List.of(new ChoreStatusAggregationDTO());
        when(households.existsById("wg")).thenReturn(true);
        when(chores.aggregateStatusByHouseholdId("wg")).thenReturn(counts);

        assertEquals(counts, service.getStatusAggregation("wg").orElseThrow());
    }

    private Chore storedChore(ChoreStatus status, String assignee, LocalDateTime completedAt, String rotationId) {
        Chore chore = new Chore("chore-1", "Clean kitchen", 3, DEADLINE, "", status, "wg", assignee, completedAt, rotationId);
        when(chores.findById(chore.getId())).thenReturn(Optional.of(chore));
        return chore;
    }

    private void loadMember(String memberId, String householdId, MemberStatus status) {
        Member member = new Member(memberId, memberId + "@example.org", householdId);
        setField(member, "id", memberId);
        setField(member, "status", status);
        when(members.findById(memberId)).thenReturn(Optional.of(member));
    }
}
