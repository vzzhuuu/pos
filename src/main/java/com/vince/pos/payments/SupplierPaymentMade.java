package com.vince.pos.payments;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Announced after a payment to a supplier is saved. Payments does not know who listens:
 * the accounting module can react to this later without payments changing.
 */
public record SupplierPaymentMade(Long paymentId, String paymentNumber, Long supplierId,
                                  BigDecimal amount, LocalDateTime paidAt, List<Line> lines) {
    public record Line(String methodCode, Long accountId, BigDecimal amount) {
    }
}