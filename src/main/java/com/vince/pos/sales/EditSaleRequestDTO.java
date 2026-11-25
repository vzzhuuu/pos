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
public class EditSaleRequestDTO {
    private Long saleId;
    private String reason;
    private Sale updatedSale;       // only discount, tax, paymentStatus and paymentTerm are used
    private List<SaleItem> items;   // the complete corrected list of lines
    private ApprovalDTO approval;
    private BigDecimal overallDiscount = BigDecimal.ZERO;   // dollar amount, same meaning as when selling

    public EditSaleRequestDTO(Long saleId, String reason, Sale updatedSale, List<SaleItem> items) {
        this(saleId, reason, updatedSale, items, null, BigDecimal.ZERO);
    }

    public EditSaleRequestDTO(Long saleId, String reason, Sale updatedSale, List<SaleItem> items,
                              ApprovalDTO approval) {
        this(saleId, reason, updatedSale, items, approval, BigDecimal.ZERO);
    }
}