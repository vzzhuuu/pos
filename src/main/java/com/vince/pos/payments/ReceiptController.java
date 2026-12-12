package com.vince.pos.payments;

import com.vince.pos.identity.Permission;
import com.vince.pos.security.ApprovalService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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

    @GetMapping("/customers")
    @PreAuthorize("isAuthenticated()")
    public List<OpenCustomerDTO> customers() {
        return receiptService.customersWithOpenInvoices();
    }

    @GetMapping("/invoices")
    @PreAuthorize("isAuthenticated()")
    public List<OpenInvoiceDTO> invoices(@RequestParam Long customerId) {
        return receiptService.openInvoices(customerId);
    }

    @GetMapping("/by-debt/{debtId}")
    @PreAuthorize("isAuthenticated()")
    public List<DebtReceiptDTO> forDebt(@PathVariable Long debtId) {
        return receiptService.receiptsForDebt(debtId);
    }
}