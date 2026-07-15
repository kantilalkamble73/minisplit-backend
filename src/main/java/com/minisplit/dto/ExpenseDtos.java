package com.minisplit.dto;

import com.minisplit.entity.SplitType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class ExpenseDtos
{

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SplitDetailRequest {
        @NotNull(message = "userId is required for each split entry")
        private UUID userId;

        /**
         * For EQUAL: ignored (may be omitted).
         * For PERCENTAGE: percentage value (0-100).
         * For EXACT: exact amount owed by this user.
         */
        private BigDecimal value;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AddExpenseRequest
    {
        @NotBlank(message = "Description is required")
        private String description;

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Amount must be greater than 0")
        private BigDecimal amount;

        @NotNull(message = "paidById is required")
        private UUID paidById;

        @NotNull(message = "splitType is required")
        private SplitType splitType;

        @NotEmpty(message = "At least one split entry is required")
        @Valid
        private List<SplitDetailRequest> splits;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ExpenseSplitResponse
    {
        private UUID userId;
        private String userName;
        private BigDecimal amountOwed;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ExpenseResponse
    {
        private UUID id;
        private String description;
        private BigDecimal amount;
        private UUID paidById;
        private String paidByName;
        private SplitType splitType;
        private List<ExpenseSplitResponse> splits;
        private Instant createdAt;
    }
}
