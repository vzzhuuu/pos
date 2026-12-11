package com.vince.pos.payments;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Announced after a payment is saved. Payments does not know who listens:
 * the accounting module can react to this later without payments changing.
 * A receipt can be paid several ways, so the methods come as lines.
 */
public record PaymentReceived(Long paymentId, String receiptNumber, Long customerId,
                              BigDecimal amount, LocalDateTime paidAt, List<Line> lines) {

    public record Line(String methodCode, Long accountId, BigDecimal amount) {
    }
}