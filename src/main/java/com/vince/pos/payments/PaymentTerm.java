package com.vince.pos.payments;

import java.time.LocalDateTime;

public enum PaymentTerm {
    COD, WEEKLY, MONTHLY;

    /** When payment falls due for a term starting at the given time. COD is due at once. */
    public LocalDateTime dueFrom(LocalDateTime start) {
        return switch (this) {
            case COD -> start;
            case WEEKLY -> start.plusDays(7);
            case MONTHLY -> start.plusDays(30);
        };
    }
}