package com.vince.pos.sales;

import com.vince.pos.security.ApprovalDTO;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReturnRequestDTO {
    private Long saleId;
    private Long saleItemId;
    private int returnQuantity;
    private String reason;
    private ApprovalDTO approval;

    public ReturnRequestDTO(Long saleId, Long saleItemId, int returnQuantity, String reason) {
        this(saleId, saleItemId, returnQuantity, reason, null);
    }
}
