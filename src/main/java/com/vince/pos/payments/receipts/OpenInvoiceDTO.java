package com.vince.pos.payments.receipts;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One open invoice, as the payment page lists it. */
public record OpenInvoiceDTO(Long debtId, String saleCode, LocalDateTime saleDate, LocalDateTime dueDate,
                             BigDecimal total, BigDecimal paid, BigDecimal remaining, String status) {
}