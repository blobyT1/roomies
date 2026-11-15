package ch.zhaw.roomies.service;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.stereotype.Service;

import ch.zhaw.roomies.model.ExpenseShare;
import ch.zhaw.roomies.model.ExpenseShareStatus;
import ch.zhaw.roomies.repository.ExpenseShareRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ExpenseShareService {
    private final ExpenseShareRepository expenseShareRepository;

    public Optional<ExpenseShare> payExpenseShare(String id, String memberId) {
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

        share.setStatus(ExpenseShareStatus.PAID);
        share.setPaidAt(LocalDateTime.now());
        return Optional.of(expenseShareRepository.save(share));
    }
}
