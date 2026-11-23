package com.vince.pos.inventory;

import lombok.Data;

@Data
public class StockAdjustmentRequestDTO {
    private Long batchId;
    private int quantityChange;   // in base units; negative removes stock
    private AdjustmentReason reason;
    private String note;
}