package com.minisplit.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public class SettlementDtos {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SettleUpRequest {
        @NotNull(message = "paidById is required")
        private UUID paidById;

        @NotNull(message = "paidToId is required")
        private UUID paidToId;

        @NotNull(message = "amount is required")
        @DecimalMin(value = "0.01", message = "amount must be greater than 0")
        private BigDecimal amount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SettlementResponse {
        private UUID id;
        private UUID paidById;
        private String paidByName;
        private UUID paidToId;
        private String paidToName;
        private BigDecimal amount;
        private Instant createdAt;
    }
}
