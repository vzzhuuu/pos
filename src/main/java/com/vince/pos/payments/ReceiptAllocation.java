package com.vince.pos.payments;

import java.math.BigDecimal;

/** How much of a receipt goes to one debt. */
public record ReceiptAllocation(Debt debt, BigDecimal amount) {
}