package com.vince.pos.payments;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Announced after a payment is saved. Payments does not know who listens:
 * the accounting module can react to this later without payments changing.
 */
public record PaymentReceived(Long paymentId, String receiptNumber, Long customerId,
                              BigDecimal amount, String methodCode, LocalDateTime paidAt) {
}