package com.minisplit.controller;

import com.minisplit.dto.SettlementDtos.SettleUpRequest;
import com.minisplit.dto.SettlementDtos.SettlementResponse;
import com.minisplit.service.SettlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/groups/{groupId}/settlements")
@RequiredArgsConstructor
public class SettlementController {

    private final SettlementService settlementService;

    @PostMapping
    public ResponseEntity<SettlementResponse> settleUp(@PathVariable UUID groupId,
                                                         @Valid @RequestBody SettleUpRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(settlementService.recordSettlement(groupId, request));
    }

    @GetMapping
    public ResponseEntity<List<SettlementResponse>> listSettlements(@PathVariable UUID groupId) {
        return ResponseEntity.ok(settlementService.listSettlements(groupId));
    }
}
