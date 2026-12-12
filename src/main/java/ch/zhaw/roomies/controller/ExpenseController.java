package ch.zhaw.roomies.controller;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.model.Expense;
import ch.zhaw.roomies.model.ExpenseCreateDTO;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.repository.ExpenseRepository;
import ch.zhaw.roomies.service.ExpensePageService;
import ch.zhaw.roomies.service.ExpensePageService.ExpensePage;
import ch.zhaw.roomies.service.ExpensePageService.Filter;
import ch.zhaw.roomies.service.ExpenseService;
import ch.zhaw.roomies.service.HouseholdAccessService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/expenses")
@RequiredArgsConstructor
public class ExpenseController {
    private final ExpenseService expenseService;
    private final ExpenseRepository expenseRepository;
    private final HouseholdAccessService access;
    private final ExpensePageService expensePageService;

    @PostMapping
    public ResponseEntity<Expense> createExpense(@RequestBody ExpenseCreateDTO expenseDTO) {
        if (access.isReal()) {
            Member creator = access.memberById(expenseDTO.getCreatedByMemberId());
            access.requireActingMember(creator.getHouseholdId(), expenseDTO.getCreatedByMemberId());
        }
        try {
            Optional<Expense> expense = expenseService.createExpense(expenseDTO.getTitle(), expenseDTO.getAmount(),
                    expenseDTO.getDate(), expenseDTO.getDeadline(), expenseDTO.getNotes(),
                    expenseDTO.getCreatedByMemberId(), expenseDTO.getMemberIds());
            if (expense.isPresent()) {
                return new ResponseEntity<>(expense.get(), HttpStatus.CREATED);
            } else {
                return new ResponseEntity<>(HttpStatus.NOT_FOUND);
            }
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
    }

    @GetMapping
    public ResponseEntity<List<Expense>> getAllExpenses(@RequestParam(required = false) String createdByMemberId) {
        List<Expense> expenses;
        if (createdByMemberId != null) {
            if (access.isReal()) {
                access.requireMember(access.memberById(createdByMemberId).getHouseholdId());
            }
            expenses = expenseRepository.findByCreatedByMemberId(createdByMemberId);
        } else if (access.isReal()) {
            var creatorIds = access.authorizedMembers(null).stream().map(Member::getId).toList();
            expenses = creatorIds.isEmpty() ? List.of() : expenseRepository.findByCreatedByMemberIdIn(creatorIds);
        } else {
            expenses = expenseRepository.findAll();
        }

        return new ResponseEntity<>(expenses, HttpStatus.OK);
    }

    @GetMapping("/paged")
    public ExpensePage getPagedExpenses(
            @RequestParam String householdId,
            @RequestParam(required = false) String actingMemberId,
            @RequestParam(defaultValue = "all") String filter,
            @RequestParam(defaultValue = "1") int pageNumber,
            @RequestParam(defaultValue = "5") int pageSize) {
        var page = ListPageRequest.create(householdId, pageNumber, pageSize,
                Sort.by(Sort.Order.desc(Expense::getDate), Sort.Order.asc(Expense::getId)));
        Filter expenseFilter;
        try {
            expenseFilter = Filter.valueOf(filter.replace('-', '_').toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid expense filter.");
        }

        String memberId = actingMemberId;
        if (access.isReal()) {
            memberId = access.requireMember(householdId).getId();
            if (actingMemberId != null && !actingMemberId.equals(memberId)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            }
        } else if (actingMemberId != null) {
            access.requireSameHousehold(access.memberById(actingMemberId), householdId);
        }
        return expensePageService.findPage(householdId, memberId, expenseFilter, page);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Expense> getExpenseById(@PathVariable String id) {
        Optional<Expense> expense = expenseRepository.findById(id);
        if (expense.isPresent()) {
            if (access.isReal()) {
                access.requireMember(access.memberById(expense.get().getCreatedByMemberId()).getHouseholdId());
            }
            return new ResponseEntity<>(expense.get(), HttpStatus.OK);
        } else {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
    }
}
