package com.vince.pos.payments;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Announced after a receipt is voided. The accounting module can listen and reverse its journal
 * entries later without payments changing, the same way it listens to PaymentReceived.
 */
public record PaymentVoided(Long paymentId, String receiptNumber, Long customerId,
                            BigDecimal amount, LocalDateTime voidedAt) {
}
