package com.minisplit.controller;

import com.minisplit.dto.BalanceDtos.BalanceResponse;
import com.minisplit.dto.BalanceDtos.SettlementPlanItem;
import com.minisplit.service.BalanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/groups/{groupId}")
@RequiredArgsConstructor
public class BalanceController {

    private final BalanceService balanceService;

    @GetMapping("/balances")
    public ResponseEntity<List<BalanceResponse>> getBalances(@PathVariable UUID groupId) {
        return ResponseEntity.ok(balanceService.getNetBalances(groupId));
    }

    @GetMapping("/simplify")
    public ResponseEntity<List<SettlementPlanItem>> simplify(@PathVariable UUID groupId) {
        return ResponseEntity.ok(balanceService.simplifyDebts(groupId));
    }
}
