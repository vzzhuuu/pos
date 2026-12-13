package com.vince.pos.payments.receipts;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * One receipt that paid (part of) a debt. amount is what went to THIS debt;
 * receiptTotal is the whole receipt, which may have covered other invoices too.
 */
public record DebtReceiptDTO(Long paymentId, String receiptNumber, LocalDateTime paidAt,
                             BigDecimal amount, BigDecimal receiptTotal, String status,
                             String createdBy, String note, List<String> methods) {
}