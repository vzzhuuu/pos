package com.vince.pos.purchasing;

// Announced when a posted purchase is moved to a different supplier.
public record PurchaseSupplierChanged(Long purchaseId, Long newSupplierId) {
}