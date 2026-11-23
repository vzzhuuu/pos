package com.vince.pos.sales;

import com.vince.pos.identity.ApprovalDTO;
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
    private ApprovalDTO approval;

    public EditSaleRequestDTO(Long saleId, String reason, Sale updatedSale, List<SaleItem> items) {
        this(saleId, reason, updatedSale, items, null);
    }
}