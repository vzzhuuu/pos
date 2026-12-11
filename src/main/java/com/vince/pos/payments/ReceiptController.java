package com.vince.pos.payments;

import com.vince.pos.identity.Permission;
import com.vince.pos.security.ApprovalService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/receipts")
public class ReceiptController {

    private final ReceiptService receiptService;
    private final ApprovalService approvalService;

    public ReceiptController(ReceiptService receiptService, ApprovalService approvalService) {
        this.receiptService = receiptService;
        this.approvalService = approvalService;
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ReceiptResult post(@RequestBody ReceiptRequestDTO request) {
        approvalService.authorise(Permission.DEBT_PAYMENT, request.approval());
        return receiptService.record(request);
    }
}