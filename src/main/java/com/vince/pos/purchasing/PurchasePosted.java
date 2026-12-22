package com.vince.pos.purchasing;

import com.vince.pos.payments.PaymentTerm;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Announced when a purchase is posted. The payables side listens for the ones paid later. */
public record PurchasePosted(Long purchaseId, Long supplierId, BigDecimal total,
                             PaymentTerm paymentTerm, LocalDateTime date) {
}