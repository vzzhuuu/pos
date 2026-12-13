package com.vince.pos.payments.receipts;

import java.math.BigDecimal;
import java.util.List;

public record ReceiptResult(Long paymentId, String receiptNumber, BigDecimal total, List<Item> invoices,
                            BigDecimal advance) {
    /** One invoice after the payment: what it received and what is still owed. */
    public record Item(Long debtId, String saleCode, BigDecimal paid, BigDecimal remaining, String status) {
    }
}