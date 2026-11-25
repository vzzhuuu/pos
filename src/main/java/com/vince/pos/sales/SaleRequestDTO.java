package com.vince.pos.sales;

import com.vince.pos.identity.ApprovalDTO;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SaleRequestDTO {
    private Sale sale;
    private List<SaleItem> items;
    private BigDecimal overallDiscount = BigDecimal.ZERO;
    private ApprovalDTO approval;
    private boolean allowNegativeStock = false;   // the browser must ask to sell beyond stock
    private String negativeStockReason;

    public SaleRequestDTO(Sale sale, List<SaleItem> items) {
        this(sale, items, BigDecimal.ZERO, null, false, null);
    }

    public SaleRequestDTO(Sale sale, List<SaleItem> items, BigDecimal overallDiscount) {
        this(sale, items, overallDiscount, null, false, null);
    }

    public SaleRequestDTO(Sale sale, List<SaleItem> items, BigDecimal overallDiscount, ApprovalDTO approval) {
        this(sale, items, overallDiscount, approval, false, null);
    }
}