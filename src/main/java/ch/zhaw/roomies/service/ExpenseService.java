package ch.zhaw.roomies.service;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.stereotype.Service;

import ch.zhaw.roomies.model.Expense;
import ch.zhaw.roomies.repository.ExpenseRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ExpenseService {
    private final ExpenseRepository expenseRepository;
    private final MemberRepository memberRepository;

    public Optional<Expense> createExpense(String title, Double amount, LocalDate date,
            LocalDate deadline, String notes, String createdByMemberId) {
        if (title == null || title.isBlank() || amount == null || !Double.isFinite(amount) || amount <= 0
                || date == null || createdByMemberId == null || createdByMemberId.isBlank()) {
            throw new IllegalArgumentException("Title, a finite positive amount, date and createdByMemberId are required.");
        }

        if (!memberRepository.existsById(createdByMemberId)) {
            return Optional.empty();
        }

        Expense expense = new Expense(null, title, amount, date, deadline,
                notes == null ? "" : notes, createdByMemberId);
        return Optional.of(expenseRepository.save(expense));
    }
}
