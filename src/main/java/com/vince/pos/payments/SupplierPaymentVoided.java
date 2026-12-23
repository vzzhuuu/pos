package com.vince.pos.payments;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Announced after a supplier payment is voided. The accounting module can listen and reverse its
 * journal entries later without payments changing, the same way it listens to SupplierPaymentMade.
 */
public record SupplierPaymentVoided(Long paymentId, String paymentNumber, Long supplierId,
                                    BigDecimal amount, LocalDateTime voidedAt) {
}