package com.vince.pos.payments;

import com.vince.pos.identity.ApprovalDTO;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DebtPaymentRequestDTO {
    private BigDecimal amount;
    private ApprovalDTO approval;
}