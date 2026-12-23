package com.vince.pos.payments.supplierpayments;

import com.vince.pos.payments.payables.Payable;

import java.math.BigDecimal;

/** How much of a supplier payment goes to one payable. */
public record PayableShare(Payable payable, BigDecimal amount) {
}