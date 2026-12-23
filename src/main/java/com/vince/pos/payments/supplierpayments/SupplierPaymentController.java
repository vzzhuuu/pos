package com.vince.pos.payments.supplierpayments;

import com.vince.pos.identity.Permission;
import com.vince.pos.security.ApprovalService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/supplier-payments")
public class SupplierPaymentController {

    private final SupplierPaymentRecordService recordService;
    private final ApprovalService approvalService;

    public SupplierPaymentController(SupplierPaymentRecordService recordService,
                                     ApprovalService approvalService) {
        this.recordService = recordService;
        this.approvalService = approvalService;
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public SupplierPaymentResult post(@RequestBody SupplierPaymentRequestDTO request) {
        approvalService.authorise(Permission.PAY_SUPPLIERS, request.approval());
        return recordService.record(request);
    }
}