package com.vince.pos.payments.receipts;

import java.math.BigDecimal;
import java.util.List;

/** The receipt that was voided and the invoices that owe the money again. */
public record VoidReceiptResult(Long paymentId, String receiptNumber, BigDecimal total,
                                List<ReceiptResult.Item> invoices) {
}
