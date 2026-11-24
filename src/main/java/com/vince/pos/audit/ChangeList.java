package com.vince.pos.audit;

import java.math.BigDecimal;
import java.util.Objects;

// Builds the "what changed" text of an audit entry: "name: A -> B; priceRetail: 5.00 -> 6.00"
public class ChangeList {

    private final StringBuilder text = new StringBuilder();

    public ChangeList add(String field, Object before, Object after) {
        if (!same(before, after)) {
            append(field + ": " + show(before) + " -> " + show(after));
        }
        return this;
    }

    // For sensitive values (a tax file number, say): records THAT it changed, never the values
    public ChangeList addHidden(String field, Object before, Object after) {
        if (!same(before, after)) {
            append(field + ": changed");
        }
        return this;
    }

    public boolean isEmpty() {
        return text.length() == 0;
    }

    @Override
    public String toString() {
        return text.toString();
    }

    private void append(String change) {
        if (text.length() > 0) {
            text.append("; ");
        }
        text.append(change);
    }

    private boolean same(Object a, Object b) {
        if (a instanceof BigDecimal x && b instanceof BigDecimal y) {
            return x.compareTo(y) == 0;   // 5.0 and 5.00 are the same price
        }
        return Objects.equals(a, b);
    }

    private String show(Object value) {
        if (value == null) return "(none)";
        if (value instanceof BigDecimal number) return number.toPlainString();
        return value.toString();
    }
}