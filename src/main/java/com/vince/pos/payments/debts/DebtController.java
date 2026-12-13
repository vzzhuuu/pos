package com.vince.pos.payments.debts;

import com.vince.pos.security.ApprovalService;
import com.vince.pos.identity.Permission;
import com.vince.pos.shared.PageResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/debts")
public class DebtController {

    private final DebtService debtService;
    private final ApprovalService approvalService;

    public DebtController(DebtService debtService, ApprovalService approvalService) {
        this.debtService = debtService;
        this.approvalService = approvalService;
    }

    @GetMapping("/search")
    public PageResponse<Debt> search(@RequestParam(required = false) String month,
                                     @RequestParam(required = false, name = "q") String text,
                                     @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "50") int size) {
        return debtService.search(month, text, page, size);
    }

    @GetMapping("/{id}")
    public Debt getById(@PathVariable Long id) {
        return debtService.getById(id);
    }

    @PostMapping("/{id}/payments")
    @PreAuthorize("isAuthenticated()")
    public DebtPaymentResult pay(@PathVariable Long id, @RequestBody DebtPaymentRequestDTO request) {
        approvalService.authorise(Permission.DEBT_PAYMENT, request.getApproval());
        return debtService.recordPayment(id, request);
    }
}