package com.vince.pos.payments.supplierpayments;

import java.math.BigDecimal;
import java.util.List;

public record SupplierPaymentResult(Long paymentId, String paymentNumber, BigDecimal total, List<Item> invoices) {
    /** One invoice after the payment: what it received and what is still owed. */
    public record Item(Long payableId, String invoice, BigDecimal paid, BigDecimal remaining, String status) {
    }
}