package com.minisplit.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Helper for exact money arithmetic. Internally works with the smallest currency unit
 * (paise/cents) as longs to avoid floating point / BigDecimal rounding surprises.
 */
public final class MoneyUtil {

    private MoneyUtil() {
    }

    public static final BigDecimal EPSILON = new BigDecimal("0.01");

    /** Converts a decimal amount (e.g. 100.50) to the smallest unit (e.g. 10050 paise). */
    public static long toSmallestUnit(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100))
                .longValueExact();
    }

    /** Converts a smallest-unit long (e.g. 10050 paise) back to a decimal amount (100.50). */
    public static BigDecimal fromSmallestUnit(long units) {
        return BigDecimal.valueOf(units, 2);
    }

    public static boolean isZero(BigDecimal amount) {
        return amount.abs().compareTo(EPSILON) < 0;
    }

    public static boolean approximatelyEquals(BigDecimal a, BigDecimal b) {
        return a.subtract(b).abs().compareTo(EPSILON) < 0;
    }
}
