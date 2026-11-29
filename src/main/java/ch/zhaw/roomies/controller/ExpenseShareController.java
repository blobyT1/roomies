package ch.zhaw.roomies.controller;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.model.Expense;
import ch.zhaw.roomies.model.ExpenseShare;
import ch.zhaw.roomies.model.ExpenseSharePaymentAggregationDTO;
import ch.zhaw.roomies.model.ExpenseSharePaymentDTO;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.repository.ExpenseRepository;
import ch.zhaw.roomies.repository.ExpenseShareRepository;
import ch.zhaw.roomies.service.ExpenseShareService;
import ch.zhaw.roomies.service.HouseholdAccessService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/expense-shares")
@RequiredArgsConstructor
public class ExpenseShareController {
    private final ExpenseShareService expenseShareService;
    private final ExpenseShareRepository expenseShareRepository;
    private final ExpenseRepository expenseRepository;
    private final HouseholdAccessService access;

    @GetMapping("/aggregation/payments")
    public ResponseEntity<List<ExpenseSharePaymentAggregationDTO>> getPaymentAggregation(@RequestParam String memberId) {
        if (access.isReal()) {
            Member member = access.memberById(memberId);
            var creators = access.authorizedMembers(member.getHouseholdId()).stream().map(Member::getId).toList();
            var expenseIds = creators.isEmpty() ? List.<String>of()
                    : expenseRepository.findByCreatedByMemberIdIn(creators).stream().map(Expense::getId).toList();
            return ResponseEntity.ok(expenseIds.isEmpty() ? List.of()
                    : expenseShareRepository.aggregatePaymentsByMemberIdInExpenses(member.getId(), expenseIds));
        }
        try {
            Optional<List<ExpenseSharePaymentAggregationDTO>> aggregation = expenseShareService.getPaymentAggregation(memberId);
            if (aggregation.isPresent()) {
                return new ResponseEntity<>(aggregation.get(), HttpStatus.OK);
            } else {
                return new ResponseEntity<>(HttpStatus.NOT_FOUND);
            }
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
    }

    @GetMapping
    public ResponseEntity<List<ExpenseShare>> getAllExpenseShares(
            @RequestParam(required = false) String expenseId,
            @RequestParam(required = false) String memberId) {
        List<ExpenseShare> shares;
        if (access.isReal()) {
            shares = findAuthorizedShares(expenseId, memberId);
        } else if (expenseId != null && memberId != null) {
            shares = expenseShareRepository.findByExpenseIdAndMemberId(expenseId, memberId);
        } else if (expenseId != null) {
            shares = expenseShareRepository.findByExpenseId(expenseId);
        } else if (memberId != null) {
            shares = expenseShareRepository.findByMemberId(memberId);
        } else {
            shares = expenseShareRepository.findAll();
        }

        return new ResponseEntity<>(shares, HttpStatus.OK);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ExpenseShare> getExpenseShareById(@PathVariable String id) {
        Optional<ExpenseShare> share = expenseShareRepository.findById(id);
        if (share.isPresent()) {
            if (access.isReal()) {
                access.requireMember(shareHousehold(share.get()));
            }
            return new ResponseEntity<>(share.get(), HttpStatus.OK);
        } else {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
    }

    @PutMapping("/{id}/pay")
    public ResponseEntity<ExpenseShare> payExpenseShare(
            @PathVariable String id, @RequestBody ExpenseSharePaymentDTO paymentDTO) {
        if (access.isReal()) {
            ExpenseShare share = expenseShareRepository.findById(id)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
            access.requireActingMember(shareHousehold(share), paymentDTO.getMemberId());
            if (!share.getMemberId().equals(paymentDTO.getMemberId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            }
        }
        try {
            Optional<ExpenseShare> share = expenseShareService.payExpenseShare(id, paymentDTO.getMemberId());
            if (share.isPresent()) {
                return new ResponseEntity<>(share.get(), HttpStatus.OK);
            } else {
                return new ResponseEntity<>(HttpStatus.NOT_FOUND);
            }
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
    }

    private List<ExpenseShare> findAuthorizedShares(String expenseId, String memberId) {
        Expense expense = expenseId == null ? null : findExpense(expenseId);
        Member recipient = memberId == null ? null : access.memberById(memberId);
        String householdId = expense != null ? expenseHousehold(expense)
                : recipient == null ? null : recipient.getHouseholdId();

        if (expense != null && recipient != null) {
            access.requireMember(householdId);
            access.requireSameHousehold(recipient, householdId);
            return expenseShareRepository.findByExpenseIdAndMemberId(expense.getId(), recipient.getId());
        }

        Map<String, String> memberHouseholds = new HashMap<>();
        for (Member member : access.authorizedMembers(householdId)) {
            memberHouseholds.put(member.getId(), member.getHouseholdId());
        }
        if (memberHouseholds.isEmpty()) {
            return List.of();
        }
        List<Expense> candidateExpenses = expense == null
                ? expenseRepository.findByCreatedByMemberIdIn(memberHouseholds.keySet()) : List.of(expense);
        Map<String, String> expenseHouseholds = new HashMap<>();
        for (Expense candidate : candidateExpenses) {
            String owner = memberHouseholds.get(candidate.getCreatedByMemberId());
            if (owner != null) {
                expenseHouseholds.put(candidate.getId(), owner);
            }
        }
        if (expenseHouseholds.isEmpty()) {
            return List.of();
        }

        var recipientIds = recipient == null ? memberHouseholds.keySet() : List.of(recipient.getId());
        // Both IDs must be in scope, and each pair must belong to the same household.
        return expenseShareRepository.findByExpenseIdInAndMemberIdIn(expenseHouseholds.keySet(), recipientIds)
                .stream().filter(share -> {
                    String owner = expenseHouseholds.get(share.getExpenseId());
                    return owner != null && owner.equals(memberHouseholds.get(share.getMemberId()));
                }).toList();
    }

    private String shareHousehold(ExpenseShare share) {
        String householdId = expenseHousehold(findExpense(share.getExpenseId()));
        access.requireSameHousehold(access.memberById(share.getMemberId()), householdId);
        return householdId;
    }

    private Expense findExpense(String id) {
        return expenseRepository.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private String expenseHousehold(Expense expense) {
        return access.memberById(expense.getCreatedByMemberId()).getHouseholdId();
    }
} 
