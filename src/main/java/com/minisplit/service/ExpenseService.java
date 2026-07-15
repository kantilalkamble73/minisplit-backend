package com.minisplit.service;

import com.minisplit.dto.ExpenseDtos.AddExpenseRequest;
import com.minisplit.dto.ExpenseDtos.ExpenseResponse;
import com.minisplit.dto.ExpenseDtos.ExpenseSplitResponse;
import com.minisplit.dto.ExpenseDtos.SplitDetailRequest;
import com.minisplit.entity.Expense;
import com.minisplit.entity.ExpenseSplit;
import com.minisplit.entity.Group;
import com.minisplit.entity.SplitType;
import com.minisplit.entity.User;
import com.minisplit.exception.BadRequestException;
import com.minisplit.exception.ResourceNotFoundException;
import com.minisplit.repository.ExpenseRepository;
import com.minisplit.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ExpenseService {

    private final ExpenseRepository expenseRepository;
    private final UserRepository userRepository;
    private final GroupService groupService;

    @Transactional
    public ExpenseResponse addExpense(UUID groupId, AddExpenseRequest request) {
        Group group = groupService.getGroupAndCheckMembership(groupId);

        Set<UUID> memberIds = group.getMembers().stream().map(User::getId).collect(Collectors.toSet());

        User paidBy = userRepository.findById(request.getPaidById())
                .orElseThrow(() -> new ResourceNotFoundException("paidBy user not found: " + request.getPaidById()));

        if (!memberIds.contains(paidBy.getId())) {
            throw new BadRequestException("The user who paid must be a member of the group");
        }

        List<SplitDetailRequest> splitRequests = request.getSplits();

        // No duplicate users in the split list
        Set<UUID> splitUserIds = new HashSet<>();
        for (SplitDetailRequest s : splitRequests) {
            if (!splitUserIds.add(s.getUserId())) {
                throw new BadRequestException("Duplicate user in split list: " + s.getUserId());
            }
            if (!memberIds.contains(s.getUserId())) {
                throw new BadRequestException("Split includes a user who is not a member of the group: " + s.getUserId());
            }
        }

        long[] shareUnits = computeShareUnits(request.getSplitType(), request.getAmount(), splitRequests);

        Expense expense = Expense.builder()
                .group(group)
                .description(request.getDescription().trim())
                .amount(request.getAmount().setScale(2, java.math.RoundingMode.HALF_UP))
                .paidBy(paidBy)
                .splitType(request.getSplitType())
                .build();

        List<ExpenseSplit> splits = new ArrayList<>();
        for (int i = 0; i < splitRequests.size(); i++) {
            UUID userId = splitRequests.get(i).getUserId();
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Split user not found: " + userId));

            ExpenseSplit split = ExpenseSplit.builder()
                    .expense(expense)
                    .user(user)
                    .amountOwed(MoneyUtil.fromSmallestUnit(shareUnits[i]))
                    .build();
            splits.add(split);
        }

        expense.getSplits().addAll(splits);
        expense = expenseRepository.save(expense);

        return toExpenseResponse(expense);
    }

    @Transactional(readOnly = true)
    public Page<ExpenseResponse> listExpenses(UUID groupId, Pageable pageable) {
        groupService.getGroupAndCheckMembership(groupId);
        return expenseRepository.findByGroupIdOrderByCreatedAtDesc(groupId, pageable)
                .map(this::toExpenseResponse);
    }

    /**
     * Computes each split member's share in the smallest currency unit (e.g. paise),
     * guaranteeing the shares sum EXACTLY to the total expense amount - no money is
     * created or lost regardless of split type or rounding.
     */
    private long[] computeShareUnits(SplitType splitType, BigDecimal totalAmount, List<SplitDetailRequest> splits) {
        long totalUnits = MoneyUtil.toSmallestUnit(totalAmount);
        int n = splits.size();
        long[] units = new long[n];

        switch (splitType) {
            case EQUAL -> {
                long base = totalUnits / n;
                long remainder = totalUnits % n;
                // Distribute the leftover smallest-currency-units one at a time to the
                // first `remainder` members (in the order supplied), so the sum is exact.
                for (int i = 0; i < n; i++) {
                    units[i] = base + (i < remainder ? 1 : 0);
                }
            }
            case PERCENTAGE -> {
                BigDecimal percentageSum = BigDecimal.ZERO;
                for (SplitDetailRequest s : splits) {
                    if (s.getValue() == null) {
                        throw new BadRequestException("Each split must include a percentage value for PERCENTAGE splits");
                    }
                    percentageSum = percentageSum.add(s.getValue());
                }
                if (!MoneyUtil.approximatelyEquals(percentageSum, new BigDecimal("100"))) {
                    throw new BadRequestException(
                            "Percentages must add up to exactly 100. Provided sum: " + percentageSum.stripTrailingZeros().toPlainString());
                }

                long runningSum = 0;
                for (int i = 0; i < n; i++) {
                    BigDecimal pct = splits.get(i).getValue();
                    BigDecimal rawUnits = BigDecimal.valueOf(totalUnits)
                            .multiply(pct)
                            .divide(new BigDecimal("100"), 0, java.math.RoundingMode.HALF_UP);
                    units[i] = rawUnits.longValueExact();
                    runningSum += units[i];
                }
                // Fix any rounding drift so the sum matches the total exactly.
                long diff = totalUnits - runningSum;
                units[n - 1] += diff;
            }
            case EXACT -> {
                BigDecimal amountSum = BigDecimal.ZERO;
                for (SplitDetailRequest s : splits) {
                    if (s.getValue() == null) {
                        throw new BadRequestException("Each split must include an exact amount value for EXACT splits");
                    }
                    amountSum = amountSum.add(s.getValue());
                }
                if (!MoneyUtil.approximatelyEquals(amountSum, totalAmount)) {
                    throw new BadRequestException(
                            "Exact split amounts must add up to the total expense amount. Provided sum: "
                                    + amountSum.stripTrailingZeros().toPlainString() + ", expected: " + totalAmount);
                }

                long runningSum = 0;
                for (int i = 0; i < n; i++) {
                    units[i] = MoneyUtil.toSmallestUnit(splits.get(i).getValue());
                    runningSum += units[i];
                }
                long diff = totalUnits - runningSum;
                units[n - 1] += diff;
            }
            default -> throw new BadRequestException("Unsupported split type: " + splitType);
        }

        return units;
    }

    private ExpenseResponse toExpenseResponse(Expense expense) {
        List<ExpenseSplitResponse> splitResponses = expense.getSplits().stream()
                .map(s -> ExpenseSplitResponse.builder()
                        .userId(s.getUser().getId())
                        .userName(s.getUser().getName())
                        .amountOwed(s.getAmountOwed())
                        .build())
                .collect(Collectors.toList());

        return ExpenseResponse.builder()
                .id(expense.getId())
                .description(expense.getDescription())
                .amount(expense.getAmount())
                .paidById(expense.getPaidBy().getId())
                .paidByName(expense.getPaidBy().getName())
                .splitType(expense.getSplitType())
                .splits(splitResponses)
                .createdAt(expense.getCreatedAt())
                .build();
    }
}
