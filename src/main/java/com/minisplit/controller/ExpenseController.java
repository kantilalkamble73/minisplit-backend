package com.minisplit.controller;

import com.minisplit.dto.ExpenseDtos.AddExpenseRequest;
import com.minisplit.dto.ExpenseDtos.ExpenseResponse;
import com.minisplit.service.ExpenseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/groups/{groupId}/expenses")
@RequiredArgsConstructor
public class ExpenseController {

    private final ExpenseService expenseService;

    @PostMapping
    public ResponseEntity<ExpenseResponse> addExpense(@PathVariable UUID groupId,
                                                        @Valid @RequestBody AddExpenseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(expenseService.addExpense(groupId, request));
    }

    @GetMapping
    public ResponseEntity<Page<ExpenseResponse>> listExpenses(@PathVariable UUID groupId,
                                                                @RequestParam(defaultValue = "0") int page,
                                                                @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(expenseService.listExpenses(groupId, pageable));
    }
}
