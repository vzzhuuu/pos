package com.vince.pos.sales;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class EditSaleRequestDTO {
    private Long saleId;
    private String reason;
    private Sale updatedSale;       // only discount, tax, paymentStatus and paymentTerm are used
    private List<SaleItem> items;   // the complete corrected list of lines
}