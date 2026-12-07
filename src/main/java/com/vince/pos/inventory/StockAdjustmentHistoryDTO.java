package com.vince.pos.inventory;

import java.time.LocalDateTime;

// One row of a product's adjustment history. A plain record, so no cost fields and no
// database objects leak into the answer.
public record StockAdjustmentHistoryDTO(
        Long id,
        LocalDateTime date,
        int quantityChange,
        String reason,
        String note,
        String username,
        Long batchId,
        LocalDateTime batchReceived,
        String supplierName) {

    static StockAdjustmentHistoryDTO from(StockAdjustment a) {
        ProductBatch batch = a.getBatch();
        return new StockAdjustmentHistoryDTO(
                a.getId(),
                a.getDate(),
                a.getQuantityChange(),
                a.getReason(),
                a.getNote(),
                a.getUser() == null ? null : a.getUser().getUsername(),
                batch == null ? null : batch.getId(),
                batch == null ? null : batch.getPurchaseDate(),
                batch == null || batch.getSupplier() == null ? null : batch.getSupplier().getName());
    }
}