package ch.zhaw.roomies.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;

import ch.zhaw.roomies.model.Expense;
import ch.zhaw.roomies.model.ExpenseShare;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.repository.ExpenseRepository;
import ch.zhaw.roomies.repository.ExpenseShareRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ExpenseService {
    private final ExpenseRepository expenseRepository;
    private final MemberRepository memberRepository;
    private final ExpenseShareRepository expenseShareRepository;
    private final MemberEligibility eligibility;

    public Optional<Expense> createExpense(String title, Double amount, LocalDate date,
            LocalDate deadline, String notes, String createdByMemberId) {
        return createExpense(title, amount, date, deadline, notes, createdByMemberId, null);
    }

    public Optional<Expense> createExpense(String title, Double amount, LocalDate date,
            LocalDate deadline, String notes, String createdByMemberId, List<String> memberIds) {
        return eligibility.execute(() -> create(title, amount, date, deadline, notes, createdByMemberId, memberIds));
    }

    private Optional<Expense> create(String title, Double amount, LocalDate date,
            LocalDate deadline, String notes, String createdByMemberId, List<String> memberIds) {
        if (title == null || title.isBlank() || amount == null || !Double.isFinite(amount) || amount <= 0
                || date == null || createdByMemberId == null || createdByMemberId.isBlank()) {
            throw new IllegalArgumentException("Title, a finite positive amount, date and createdByMemberId are required.");
        }

        List<Double> shareAmounts = new ArrayList<>();
        if (memberIds == null) {
            if (!memberRepository.existsById(createdByMemberId)) {
                return Optional.empty();
            }
        } else {
            if (memberIds.isEmpty()) {
                throw new IllegalArgumentException("Select at least one member for splitting.");
            }

            Set<String> selectedIds = new HashSet<>();
            for (String memberId : memberIds) {
                if (memberId == null || memberId.isBlank() || !selectedIds.add(memberId)) {
                    throw new IllegalArgumentException("Selected member IDs must be nonblank and unique.");
                }
            }

            Optional<Member> creator = memberRepository.findById(createdByMemberId);
            if (creator.isEmpty()) {
                return Optional.empty();
            }

            for (String memberId : memberIds) {
                Optional<Member> member = memberRepository.findById(memberId);
                if (member.isEmpty()) {
                    return Optional.empty();
                }
                if (!creator.get().getHouseholdId().equals(member.get().getHouseholdId())) {
                    throw new IllegalArgumentException("Selected members must belong to the creator's household.");
                }
                eligibility.lockActive(member.get().getId());
            }

            long totalCents = toCents(amount);
            long baseCents = totalCents / memberIds.size();
            long remainingCents = totalCents % memberIds.size();
            for (int index = 0; index < memberIds.size(); index++) {
                // The request order deterministically decides who receives a remaining cent.
                long shareCents = baseCents + (index < remainingCents ? 1 : 0);
                double shareAmount = shareCents / 100.0;
                if (toCents(shareAmount) != shareCents) {
                    throw new IllegalArgumentException("The share amount cannot be represented precisely in cents.");
                }
                shareAmounts.add(shareAmount);
            }
        }

        if (memberIds == null || !memberIds.contains(createdByMemberId)) {
            eligibility.lockActive(createdByMemberId);
        }
        Expense expense = new Expense(null, title, amount, date, deadline,
                notes == null ? "" : notes, createdByMemberId);
        Expense savedExpense = expenseRepository.save(expense);
        if (memberIds != null) {
            List<ExpenseShare> shares = new ArrayList<>();
            for (int index = 0; index < memberIds.size(); index++) {
                shares.add(new ExpenseShare(savedExpense.getId(), memberIds.get(index), shareAmounts.get(index)));
            }
            expenseShareRepository.saveAll(shares);
        }
        return Optional.of(savedExpense);
    }

    private long toCents(double amount) {
        double scaledAmount = amount * 100.0;
        if (!Double.isFinite(scaledAmount) || scaledAmount >= Long.MAX_VALUE) {
            throw new IllegalArgumentException("The amount is too large for splitting in cents.");
        }
        long cents = Math.round(scaledAmount);
        if (Double.compare(cents / 100.0, amount) != 0) {
            throw new IllegalArgumentException("Splitting requires an amount in whole cents.");
        }
        return cents;
    }
}
