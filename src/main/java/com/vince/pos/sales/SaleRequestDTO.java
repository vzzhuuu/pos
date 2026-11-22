package com.vince.pos.sales;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SaleRequestDTO {
    private Sale sale;
    private List<SaleItem> items;
    private BigDecimal overallDiscount = BigDecimal.ZERO;   // the dollar amount from the "Overall Discount" box

    public SaleRequestDTO(Sale sale, List<SaleItem> items) {
        this.sale = sale;
        this.items = items;
    }
}
