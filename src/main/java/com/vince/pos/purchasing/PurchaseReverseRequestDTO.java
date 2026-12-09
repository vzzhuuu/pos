package com.vince.pos.purchasing;

import com.vince.pos.security.ApprovalDTO;
import lombok.Data;

@Data
public class PurchaseReverseRequestDTO {
    private String reason;
    private ApprovalDTO approval;
}