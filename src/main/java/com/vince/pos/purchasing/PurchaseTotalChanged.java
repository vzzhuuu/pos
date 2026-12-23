package com.vince.pos.purchasing;

import java.math.BigDecimal;

// Announced when a posted purchase's total changes (a cost was corrected).
public record PurchaseTotalChanged(Long purchaseId, BigDecimal newTotal) {
}