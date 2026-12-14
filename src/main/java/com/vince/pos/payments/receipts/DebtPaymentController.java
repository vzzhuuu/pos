package com.vince.pos.payments.receipts;

import com.vince.pos.identity.Permission;
import com.vince.pos.payments.debts.DebtPaymentRequestDTO;
import com.vince.pos.payments.debts.DebtPaymentResult;
import com.vince.pos.security.ApprovalService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** The quick "pay this one invoice" action. Same URL as before, now served from the receipt side. */
@RestController
@RequestMapping("/api/debts")
public class DebtPaymentController {

    private final ReceiptService receiptService;
    private final ApprovalService approvalService;

    public DebtPaymentController(ReceiptService receiptService, ApprovalService approvalService) {
        this.receiptService = receiptService;
        this.approvalService = approvalService;
    }

    @PostMapping("/{id}/payments")
    @PreAuthorize("isAuthenticated()")
    public DebtPaymentResult pay(@PathVariable Long id, @RequestBody DebtPaymentRequestDTO request) {
        approvalService.authorise(Permission.DEBT_PAYMENT, request.getApproval());
        return receiptService.payDebt(id, request);
    }
}