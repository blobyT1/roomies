package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionOperations;

import ch.zhaw.roomies.config.RoomiesEnvironment;
import ch.zhaw.roomies.model.ExpenseShare;
import ch.zhaw.roomies.model.ExpenseSharePaymentAggregationDTO;
import ch.zhaw.roomies.model.ExpenseShareStatus;
import ch.zhaw.roomies.repository.ExpenseShareRepository;
import ch.zhaw.roomies.repository.MemberRepository;

@ExtendWith(MockitoExtension.class)
class ExpenseShareServiceTests {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-30T23:30:00Z"), ZoneId.of("Europe/Zurich"));

    @Mock private ExpenseShareRepository shares;
    @Mock private MemberRepository members;
    private ExpenseShareService service;

    @BeforeEach
    void setUp() {
        var eligibility = new MemberEligibility(new RoomiesEnvironment("REAL", "RoomiesReal", ""), members,
                Optional.of(TransactionOperations.withoutTransaction()));
        service = new ExpenseShareService(shares, members, eligibility, CLOCK);
    }

    @Test
    void payExpenseShareRecordsPaidStatusAndZurichTimestampForTheOwner() {
        var share = loadShare();
        when(members.touchActiveMember("anna")).thenReturn(1L);
        when(shares.save(share)).thenReturn(share);

        ExpenseShare paid = service.payExpenseShare("share-1", "anna").orElseThrow();

        assertEquals(ExpenseShareStatus.PAID, paid.getStatus());
        assertEquals(LocalDateTime.of(2026, 12, 1, 0, 30), paid.getPaidAt());
        var writes = inOrder(members, shares);
        writes.verify(members).touchActiveMember("anna");
        writes.verify(shares).save(share);
    }

    @Test
    void payExpenseShareRejectsAnotherMember() {
        var share = loadShare();

        assertThrows(IllegalArgumentException.class, () -> service.payExpenseShare("share-1", "luca"));

        assertEquals(ExpenseShareStatus.OPEN, share.getStatus());
        verifyNoInteractions(members);
        verify(shares, never()).save(any());
    }

    @Test
    void payExpenseShareRejectsAnInactiveOwner() {
        var share = loadShare();
        when(members.touchActiveMember("anna")).thenReturn(0L);

        assertThrows(IllegalArgumentException.class, () -> service.payExpenseShare("share-1", "anna"));

        assertEquals(ExpenseShareStatus.OPEN, share.getStatus());
        assertNull(share.getPaidAt());
        verify(shares, never()).save(any());
    }

    @Test
    void payExpenseShareRejectsAnAlreadyPaidShareAndPreservesItsTimestamp() {
        var share = loadShare();
        LocalDateTime firstPayment = LocalDateTime.of(2026, 11, 28, 15, 0);
        share.setStatus(ExpenseShareStatus.PAID);
        share.setPaidAt(firstPayment);

        assertThrows(IllegalArgumentException.class, () -> service.payExpenseShare("share-1", "anna"));

        assertEquals(firstPayment, share.getPaidAt());
        verify(shares, never()).save(any());
    }

    @Test
    void payExpenseShareReturnsEmptyWhenTheShareDoesNotExist() {
        assertTrue(service.payExpenseShare("missing", "anna").isEmpty());
        verify(shares).findById("missing");
        verifyNoMoreInteractions(shares);
        verifyNoInteractions(members);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void payExpenseShareRequiresAMemberId(String memberId) {
        assertThrows(IllegalArgumentException.class, () -> service.payExpenseShare("share-1", memberId));
        verifyNoInteractions(shares, members);
    }

    @Test
    void paymentAggregationReturnsTheRepositoryResultForAnExistingMember() {
        var totals = List.of(new ExpenseSharePaymentAggregationDTO());
        when(members.existsById("anna")).thenReturn(true);
        when(shares.aggregatePaymentsByMemberId("anna")).thenReturn(totals);

        assertEquals(totals, service.getPaymentAggregation("anna").orElseThrow());
    }

    @Test
    void paymentAggregationReturnsEmptyForAnUnknownMember() {
        assertTrue(service.getPaymentAggregation("missing").isEmpty());
        verifyNoInteractions(shares);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void paymentAggregationRequiresAMemberId(String memberId) {
        assertThrows(IllegalArgumentException.class, () -> service.getPaymentAggregation(memberId));
        verifyNoInteractions(shares, members);
    }

    private ExpenseShare loadShare() {
        var share = new ExpenseShare("expense-1", "anna", 10.01);
        when(shares.findById("share-1")).thenReturn(Optional.of(share));
        return share;
    }
}
