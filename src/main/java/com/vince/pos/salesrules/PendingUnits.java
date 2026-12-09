package com.vince.pos.salesrules;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Turns the (id, units) rows of the cost-pending queries into a lookup by id
public final class PendingUnits {

    private PendingUnits() {
    }

    public static Map<Long, Long> byId(List<Object[]> rows) {
        Map<Long, Long> result = new HashMap<>();
        for (Object[] row : rows) {
            result.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return result;
    }
}