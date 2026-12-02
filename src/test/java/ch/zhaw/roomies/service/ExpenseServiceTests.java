package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.util.ReflectionTestUtils.setField;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionOperations;

import ch.zhaw.roomies.config.RoomiesEnvironment;
import ch.zhaw.roomies.model.Expense;
import ch.zhaw.roomies.model.ExpenseShare;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberStatus;
import ch.zhaw.roomies.repository.ExpenseRepository;
import ch.zhaw.roomies.repository.ExpenseShareRepository;
import ch.zhaw.roomies.repository.MemberRepository;

@ExtendWith(MockitoExtension.class)
class ExpenseServiceTests {
    private static final LocalDate DATE = LocalDate.of(2026, 11, 25);
    private static final LocalDate DEADLINE = DATE.plusDays(5);

    @Mock private ExpenseRepository expenses;
    @Mock private MemberRepository members;
    @Mock private ExpenseShareRepository shares;
    @Captor private ArgumentCaptor<Expense> savedExpense;
    @Captor private ArgumentCaptor<List<ExpenseShare>> savedShares;
    private ExpenseService service;

    @BeforeEach
    void setUp() {
        var eligibility = new MemberEligibility(new RoomiesEnvironment("REAL", "RoomiesReal", ""), members,
                Optional.of(TransactionOperations.withoutTransaction()));
        service = new ExpenseService(expenses, members, shares, eligibility);
    }

    @Test
    void activeCreatorCanRecordAnExpenseWithoutOptionalFieldsOrShares() {
        when(members.existsById("anna")).thenReturn(true);
        when(members.touchActiveMember("anna")).thenReturn(1L);
        when(expenses.save(any(Expense.class))).thenAnswer(call -> call.getArgument(0));

        Expense created = service.createExpense("Supplies", 0.01, DATE, null, null, "anna").orElseThrow();

        assertEquals("Supplies", created.getTitle());
        assertEquals(0.01, created.getAmount(), 0.000001);
        assertEquals(DATE, created.getDate());
        assertEquals("anna", created.getCreatedByMemberId());
        assertEquals("", created.getNotes());
        assertNull(created.getDeadline());
        verify(expenses).save(created);
        verifyNoInteractions(shares);
    }

    @ParameterizedTest
    @CsvSource({"2, 100.01, '5001 5000'", "3, 100.00, '3334 3333 3333'", "4, 100.03, '2501 2501 2501 2500'"})
    void selectedMembersReceiveRemainderCentsInRequestOrder(int count, double amount, String expectedCents) {
        List<String> participants = List.of("zoe", "max", "luca", "bea").subList(0, count);
        loadMember("anna", "wg", MemberStatus.ACTIVE);
        when(members.touchActiveMember("anna")).thenReturn(1L);
        for (String id : participants) {
            loadMember(id, "wg", MemberStatus.ACTIVE);
            when(members.touchActiveMember(id)).thenReturn(1L);
        }
        var persisted = new Expense("expense-1", "Supplies", amount, DATE, DEADLINE, "Receipt available", "anna");
        when(expenses.save(any(Expense.class))).thenReturn(persisted);

        Expense result = service.createExpense("Supplies", amount, DATE, DEADLINE, "Receipt available", "anna",
                participants).orElseThrow();

        assertSame(persisted, result);
        verify(expenses).save(savedExpense.capture());
        assertEquals(DEADLINE, savedExpense.getValue().getDeadline());
        assertEquals("Receipt available", savedExpense.getValue().getNotes());
        assertEquals(amount, savedExpense.getValue().getAmount(), 0.000001);
        verify(shares).saveAll(savedShares.capture());
        List<ExpenseShare> allocations = savedShares.getValue();
        assertEquals(participants, allocations.stream().map(ExpenseShare::getMemberId).toList());
        assertTrue(allocations.stream().allMatch(share -> persisted.getId().equals(share.getExpenseId())));
        List<Long> cents = allocations.stream().map(share -> Math.round(share.getAmountShare() * 100)).toList();
        assertEquals(Arrays.stream(expectedCents.split(" ")).map(Long::valueOf).toList(), cents);
        assertEquals(Math.round(amount * 100), cents.stream().mapToLong(Long::longValue).sum());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(doubles = {0, -0.01, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void createExpenseRejectsMissingNonpositiveAndNonfiniteAmounts(Double amount) {
        assertThrows(IllegalArgumentException.class,
                () -> service.createExpense("Supplies", amount, DATE, null, null, "anna"));
        verifyNoInteractions(members, expenses, shares);
    }

    @ParameterizedTest
    @ValueSource(doubles = {10.001, Double.MAX_VALUE})
    void splittingRejectsAmountsThatCannotBeStoredInWholeCents(double amount) {
        loadMember("anna", "wg", MemberStatus.ACTIVE);
        when(members.touchActiveMember("anna")).thenReturn(1L);

        assertThrows(IllegalArgumentException.class,
                () -> service.createExpense("Supplies", amount, DATE, null, null, "anna", List.of("anna")));
        verifyNoInteractions(expenses, shares);
    }

    @ParameterizedTest
    @CsvSource(value = {"NULL, 2026-11-25, anna", "' ', 2026-11-25, anna", "Supplies, NULL, anna",
            "Supplies, 2026-11-25, NULL", "Supplies, 2026-11-25, ' '"}, nullValues = "NULL")
    void createExpenseRejectsMissingRequiredFields(String title, LocalDate date, String creatorId) {
        assertThrows(IllegalArgumentException.class,
                () -> service.createExpense(title, 10.0, date, null, null, creatorId));
        verifyNoInteractions(members, expenses, shares);
    }

    @Test
    void createExpenseReturnsEmptyForAnUnknownCreator() {
        assertTrue(service.createExpense("Supplies", 10.0, DATE, null, null, "missing").isEmpty());
        verify(members).existsById("missing");
        verifyNoInteractions(expenses, shares);
    }

    @Test
    void inactiveCreatorCannotSaveAnExpense() {
        when(members.existsById("anna")).thenReturn(true);
        when(members.touchActiveMember("anna")).thenReturn(0L);

        assertThrows(IllegalArgumentException.class,
                () -> service.createExpense("Supplies", 10.0, DATE, null, null, "anna"));
        verifyNoInteractions(expenses, shares);
    }

    @Test
    void splittingRejectsDuplicateParticipantsBeforeSaving() {
        assertThrows(IllegalArgumentException.class,
                () -> service.createExpense("Supplies", 10.0, DATE, null, null, "anna", List.of("anna", "anna")));
        verifyNoInteractions(members, expenses, shares);
    }

    @Test
    void splittingRejectsAnExplicitlyEmptyParticipantList() {
        assertThrows(IllegalArgumentException.class,
                () -> service.createExpense("Supplies", 10.0, DATE, null, null, "anna", List.of()));
        verifyNoInteractions(members, expenses, shares);
    }

    @ParameterizedTest
    @CsvSource({"other-wg, ACTIVE", "wg, INACTIVE"})
    void splittingRejectsForeignOrInactiveParticipants(String householdId, MemberStatus status) {
        loadMember("anna", "wg", MemberStatus.ACTIVE);
        loadMember("luca", householdId, status);

        assertThrows(IllegalArgumentException.class,
                () -> service.createExpense("Supplies", 10.0, DATE, null, null, "anna", List.of("luca")));
        verifyNoInteractions(expenses, shares);
    }

    private void loadMember(String id, String householdId, MemberStatus status) {
        Member member = new Member(id, id + "@example.org", householdId);
        setField(member, "id", id);
        setField(member, "status", status);
        when(members.findById(id)).thenReturn(Optional.of(member));
    }
}
