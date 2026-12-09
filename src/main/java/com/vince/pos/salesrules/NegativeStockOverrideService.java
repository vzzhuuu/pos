package com.vince.pos.salesrules;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.security.ApprovalDTO;
import com.vince.pos.security.ApprovalService;
import com.vince.pos.identity.Permission;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;

@Service
public class NegativeStockOverrideService {

    private final ApprovalService approvalService;
    private final AuditService auditService;

    public NegativeStockOverrideService(ApprovalService approvalService, AuditService auditService) {
        this.approvalService = approvalService;
        this.auditService = auditService;
    }

    // Called when a line is short of stock and the browser asked to sell anyway
    public void authorise(ApprovalDTO approval, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new ValidationException("A reason is required to sell below zero stock");
        }
        approvalService.authorise(Permission.OVERRIDE_NEGATIVE_STOCK, approval);
    }

    public void record(Long saleId, String reason, String details) {
        auditService.record(AuditAction.NEGATIVE_STOCK_OVERRIDE, "Sale", saleId, reason, details);
    }
}