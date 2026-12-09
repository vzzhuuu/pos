package com.vince.pos.sales;

import com.vince.pos.security.ApprovalDTO;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReverseSaleRequestDTO {
    private String reason;
    private ApprovalDTO approval;
}