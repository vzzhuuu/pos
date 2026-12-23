package com.vince.pos.payments.supplierpayments;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * One supplier payment that paid (part of) an invoice. amount is what went to THIS invoice;
 * paymentTotal is the whole payment, which may have covered other invoices too.
 */
public record PayablePaymentDTO(Long paymentId, String paymentNumber, LocalDateTime paidAt,
                                BigDecimal amount, BigDecimal paymentTotal, String status,
                                String createdBy, String note, List<String> methods) {
}