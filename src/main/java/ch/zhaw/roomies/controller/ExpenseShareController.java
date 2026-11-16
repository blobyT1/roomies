package ch.zhaw.roomies.controller;

import java.util.List;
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

import ch.zhaw.roomies.model.ExpenseShare;
import ch.zhaw.roomies.model.ExpenseSharePaymentAggregationDTO;
import ch.zhaw.roomies.model.ExpenseSharePaymentDTO;
import ch.zhaw.roomies.repository.ExpenseShareRepository;
import ch.zhaw.roomies.service.ExpenseShareService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/expense-shares")
@RequiredArgsConstructor
public class ExpenseShareController {
    private final ExpenseShareService expenseShareService;
    private final ExpenseShareRepository expenseShareRepository;

    @GetMapping("/aggregation/payments")
    public ResponseEntity<List<ExpenseSharePaymentAggregationDTO>> getPaymentAggregation(@RequestParam String memberId) {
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
        if (expenseId != null && memberId != null) {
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
            return new ResponseEntity<>(share.get(), HttpStatus.OK);
        } else {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
    }

    @PutMapping("/{id}/pay")
    public ResponseEntity<ExpenseShare> payExpenseShare(
            @PathVariable String id, @RequestBody ExpenseSharePaymentDTO paymentDTO) {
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
} 
