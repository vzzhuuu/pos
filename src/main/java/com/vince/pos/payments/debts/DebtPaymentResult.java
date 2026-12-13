package com.vince.pos.payments.debts;

/** What paying a debt gives back: the updated debt and the receipt that was just issued. */
public record DebtPaymentResult(Debt debt, String receiptNumber) {
}