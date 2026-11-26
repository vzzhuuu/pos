package com.vince.pos.purchasing;

import com.vince.pos.identity.ApprovalDTO;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class PurchaseCostCorrectionDTO {
    private BigDecimal newBuyPrice;   // per purchase unit (e.g. per carton), same as when the purchase was entered
    private String reason;
    private ApprovalDTO approval;
}