package com.minisplit;

import com.minisplit.service.MoneyUtil;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Plain unit tests (no Spring context) for the money-handling primitives that
 * back the split calculation and debt simplification logic.
 */
class MoneySplitLogicTest {

    @Test
    void toSmallestUnit_and_back_areInverses() {
        assertEquals(10050L, MoneyUtil.toSmallestUnit(new BigDecimal("100.50")));
        assertEquals(new BigDecimal("100.50"), MoneyUtil.fromSmallestUnit(10050L));
    }

    @Test
    void equalSplit_ofNonDivisibleAmount_conservesTotal() {
        // ₹100 split 3 ways: 33.34 + 33.33 + 33.33 = 100.00 exactly
        long total = MoneyUtil.toSmallestUnit(new BigDecimal("100.00"));
        int n = 3;
        long base = total / n;
        long remainder = total % n;

        long sum = 0;
        for (int i = 0; i < n; i++) {
            long share = base + (i < remainder ? 1 : 0);
            sum += share;
        }
        assertEquals(total, sum);
    }

    @Test
    void approximatelyEquals_toleratesTinyFloatNoise() {
        assertTrue(MoneyUtil.approximatelyEquals(new BigDecimal("99.995"), new BigDecimal("100.00")));
        assertFalse(MoneyUtil.approximatelyEquals(new BigDecimal("95.00"), new BigDecimal("100.00")));
    }
}
