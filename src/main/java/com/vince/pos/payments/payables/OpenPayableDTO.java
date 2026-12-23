package com.vince.pos.payments.payables;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One open supplier invoice, as the supplier payment page will list it. */
public record OpenPayableDTO(Long payableId, Long purchaseId, String supplierInvoiceNumber,
                             LocalDateTime purchaseDate, LocalDateTime dueDate,
                             BigDecimal total, BigDecimal paid, BigDecimal remaining, String status) {
}