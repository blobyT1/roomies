package ch.zhaw.roomies.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import ch.zhaw.roomies.model.ExpenseShare;
import ch.zhaw.roomies.model.ExpenseSharePaymentAggregationDTO;
import ch.zhaw.roomies.model.ExpenseShareStatus;
import ch.zhaw.roomies.repository.ExpenseShareRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ExpenseShareService {
    private final ExpenseShareRepository expenseShareRepository;
    private final MemberRepository memberRepository;
    private final MemberEligibility eligibility;
    private final Clock choreRotationClock;

    public Optional<List<ExpenseSharePaymentAggregationDTO>> getPaymentAggregation(String memberId) {
        if (memberId == null || memberId.isBlank()) {
            throw new IllegalArgumentException("MemberId is required.");
        }

        if (!memberRepository.existsById(memberId)) {
            return Optional.empty();
        }

        return Optional.of(expenseShareRepository.aggregatePaymentsByMemberId(memberId));
    }

    public Optional<ExpenseShare> payExpenseShare(String id, String memberId) {
        return eligibility.execute(() -> pay(id, memberId));
    }

    private Optional<ExpenseShare> pay(String id, String memberId) {
        if (memberId == null || memberId.isBlank()) {
            throw new IllegalArgumentException("MemberId is required.");
        }

        Optional<ExpenseShare> result = expenseShareRepository.findById(id);
        if (result.isEmpty()) {
            return Optional.empty();
        }

        ExpenseShare share = result.get();
        if (!memberId.equals(share.getMemberId()) || share.getStatus() != ExpenseShareStatus.OPEN) {
            throw new IllegalArgumentException("Only the assigned member can confirm an open expense share.");
        }

        eligibility.lockActive(memberId);
        share.setStatus(ExpenseShareStatus.PAID);
        share.setPaidAt(LocalDateTime.now(choreRotationClock));
        return Optional.of(expenseShareRepository.save(share));
    }
}
