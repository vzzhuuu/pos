package com.vince.pos.purchasing;

// Announced when a purchase is reversed, so other parts (like payables) can react or refuse.
public record PurchaseReversed(Long purchaseId) {
}