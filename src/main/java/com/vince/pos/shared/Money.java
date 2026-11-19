package com.vince.pos.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;

// Small helpers so money maths is written the same way everywhere.
public final class Money {

    private Money() {}

    // Money amounts are always stored with 2 decimal places.
    public static BigDecimal round(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    // Converts whatever a JPQL query returned (BigDecimal, Long, Double...) into a BigDecimal.
    public static BigDecimal of(Object value) {
        if (value == null) return BigDecimal.ZERO;
        if (value instanceof BigDecimal b) return b;
        return new BigDecimal(value.toString());
    }
}