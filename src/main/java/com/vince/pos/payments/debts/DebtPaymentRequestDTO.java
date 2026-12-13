package com.vince.pos.payments.debts;

import com.vince.pos.security.ApprovalDTO;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DebtPaymentRequestDTO {
    private BigDecimal amount;
    private ApprovalDTO approval;
    private String methodCode;       // empty means CASH
    private Long accountId;          // the shop account that received it (bank transfer, QRIS)
    private String reference;
    private String chequeNumber;
    private LocalDate chequeDueDate;
    private String note;
}