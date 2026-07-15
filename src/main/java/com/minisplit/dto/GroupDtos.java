package com.minisplit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class GroupDtos {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateGroupRequest {
        @NotBlank(message = "Group name is required")
        private String name;

        /** Emails of existing registered users to add as members (creator is added automatically). */
        @NotEmpty(message = "At least one member email is required")
        private List<String> memberEmails;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GroupResponse {
        private UUID id;
        private String name;
        private List<UserSummary> members;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GroupDetailResponse {
        private UUID id;
        private String name;
        private List<UserSummary> members;
        private List<ActivityItem> recentActivity;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActivityItem {
        private String type; // EXPENSE or SETTLEMENT
        private UUID id;
        private String description;
        private java.math.BigDecimal amount;
        private String actorName;   // paidBy for expense/settlement
        private String targetName;  // paidTo for settlement, null for expense
        private Instant createdAt;
    }
}
