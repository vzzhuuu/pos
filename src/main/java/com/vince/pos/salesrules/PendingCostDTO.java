package com.vince.pos.salesrules;

import java.time.LocalDateTime;
import java.util.List;

// One product that has sales waiting for a purchase to be entered
public record PendingCostDTO(Long productId, String productName, int pendingQuantity,
                             List<PendingSale> sales) {

    public record PendingSale(Long saleId, String saleCode, LocalDateTime saleDate, int quantity) {
    }
}