package com.vince.pos.sales;

import com.vince.pos.identity.ApprovalService;
import com.vince.pos.identity.Permission;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/debts")
public class DebtController {

    private final DebtService debtService;
    private final ApprovalService approvalService;

    public DebtController(DebtService debtService, ApprovalService approvalService) {
        this.debtService = debtService;
        this.approvalService = approvalService;
    }

    @GetMapping
    public List<Debt> getAll() {
        return debtService.getAll();
    }

    @GetMapping("/{id}")
    public Debt getById(@PathVariable Long id) {
        return debtService.getById(id);
    }

    @PostMapping("/{id}/payments")
    @PreAuthorize("isAuthenticated()")
    public Debt pay(@PathVariable Long id, @RequestBody DebtPaymentRequestDTO request) {
        approvalService.authorise(Permission.DEBT_PAYMENT, request.getApproval());
        return debtService.recordPayment(id, request.getAmount());
    }
}