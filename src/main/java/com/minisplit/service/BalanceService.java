package com.minisplit.service;

import com.minisplit.dto.BalanceDtos.BalanceResponse;
import com.minisplit.dto.BalanceDtos.SettlementPlanItem;
import com.minisplit.entity.Expense;
import com.minisplit.entity.ExpenseSplit;
import com.minisplit.entity.Group;
import com.minisplit.entity.Settlement;
import com.minisplit.entity.User;
import com.minisplit.repository.ExpenseRepository;
import com.minisplit.repository.SettlementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BalanceService {

    private final ExpenseRepository expenseRepository;
    private final SettlementRepository settlementRepository;
    private final GroupService groupService;

    /**
     * Computes each member's NET balance for the group: positive = overall owed money,
     * negative = overall owes money. Every expense (as payer, and as a share-owner) and
     * every settlement (as payer and as receiver) across the WHOLE group is netted out
     * into a single number per person.
     */
    @Transactional(readOnly = true)
    public List<BalanceResponse> getNetBalances(UUID groupId) {
        Group group = groupService.getGroupAndCheckMembership(groupId);

        // userId -> net balance in smallest currency unit (paise)
        Map<UUID, Long> balanceUnits = new LinkedHashMap<>();
        Map<UUID, String> names = new LinkedHashMap<>();
        for (User member : group.getMembers()) {
            balanceUnits.put(member.getId(), 0L);
            names.put(member.getId(), member.getName());
        }

        List<Expense> expenses = expenseRepository.findByGroupId(groupId);
        for (Expense expense : expenses) {
            UUID payerId = expense.getPaidBy().getId();
            long amountUnits = MoneyUtil.toSmallestUnit(expense.getAmount());
            balanceUnits.merge(payerId, amountUnits, Long::sum);

            for (ExpenseSplit split : expense.getSplits()) {
                UUID owerId = split.getUser().getId();
                long owedUnits = MoneyUtil.toSmallestUnit(split.getAmountOwed());
                balanceUnits.merge(owerId, -owedUnits, Long::sum);
            }
        }

        List<Settlement> settlements = settlementRepository.findByGroupId(groupId);
        for (Settlement settlement : settlements) {
            long amountUnits = MoneyUtil.toSmallestUnit(settlement.getAmount());
            // Paying off a debt increases the payer's net position (less negative / more positive)
            balanceUnits.merge(settlement.getPaidBy().getId(), amountUnits, Long::sum);
            // ...and decreases the receiver's net position (they've now been paid what was owed)
            balanceUnits.merge(settlement.getPaidTo().getId(), -amountUnits, Long::sum);
        }

        List<BalanceResponse> result = new ArrayList<>();
        for (Map.Entry<UUID, Long> entry : balanceUnits.entrySet()) {
            result.add(BalanceResponse.builder()
                    .userId(entry.getKey())
                    .userName(names.get(entry.getKey()))
                    .netBalance(MoneyUtil.fromSmallestUnit(entry.getValue()))
                    .build());
        }
        return result;
    }

    /**
     * Produces the MINIMUM number of transactions needed to settle the group, given the
     * current net balances. Greedy strategy: repeatedly match whoever owes the MOST with
     * whoever is owed the MOST, settle as much of that pair as possible, and repeat until
     * everyone is at zero. Members already at zero never appear in the plan.
     */
    @Transactional(readOnly = true)
    public List<SettlementPlanItem> simplifyDebts(UUID groupId) {
        List<BalanceResponse> balances = getNetBalances(groupId);

        // Working list of [userId, units] pairs, ignoring anyone already settled (< 1 paisa).
        List<MutableBalance> working = new ArrayList<>();
        for (BalanceResponse b : balances) {
            long units = MoneyUtil.toSmallestUnit(b.getNetBalance());
            if (units != 0) {
                working.add(new MutableBalance(b.getUserId(), b.getUserName(), units));
            }
        }

        List<SettlementPlanItem> plan = new ArrayList<>();

        // Safety guard against any pathological rounding case: cap iterations at n^2.
        int maxIterations = working.size() * working.size() + 5;
        int iterations = 0;

        while (iterations++ < maxIterations) {
            MutableBalance maxCreditor = null; // most positive (owed the most)
            MutableBalance maxDebtor = null;   // most negative (owes the most)

            for (MutableBalance mb : working) {
                if (mb.units > 0 && (maxCreditor == null || mb.units > maxCreditor.units)) {
                    maxCreditor = mb;
                }
                if (mb.units < 0 && (maxDebtor == null || mb.units < maxDebtor.units)) {
                    maxDebtor = mb;
                }
            }

            if (maxCreditor == null || maxDebtor == null) {
                break; // everyone settled
            }

            long settleUnits = Math.min(maxCreditor.units, -maxDebtor.units);

            plan.add(SettlementPlanItem.builder()
                    .fromUserId(maxDebtor.userId)
                    .fromUserName(maxDebtor.userName)
                    .toUserId(maxCreditor.userId)
                    .toUserName(maxCreditor.userName)
                    .amount(MoneyUtil.fromSmallestUnit(settleUnits))
                    .build());

            maxCreditor.units -= settleUnits;
            maxDebtor.units += settleUnits;

            working.removeIf(mb -> mb.units == 0);
        }

        return plan;
    }

    private static class MutableBalance {
        final UUID userId;
        final String userName;
        long units;

        MutableBalance(UUID userId, String userName, long units) {
            this.userId = userId;
            this.userName = userName;
            this.units = units;
        }
    }
}
