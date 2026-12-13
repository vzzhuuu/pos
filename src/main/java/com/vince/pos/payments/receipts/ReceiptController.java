package com.vince.pos.payments.receipts;

import com.vince.pos.identity.Permission;
import com.vince.pos.payments.debts.OpenCustomerDTO;
import com.vince.pos.payments.debts.OpenInvoiceDTO;
import com.vince.pos.security.ApprovalService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/receipts")
public class ReceiptController {

    private final ReceiptService receiptService;
    private final ApprovalService approvalService;
    private final ReceiptVoidService receiptVoidService;

    public ReceiptController(ReceiptService receiptService, ApprovalService approvalService,
                             ReceiptVoidService receiptVoidService) {
        this.receiptService = receiptService;
        this.approvalService = approvalService;
        this.receiptVoidService = receiptVoidService;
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

    @PostMapping("/{id}/void")
    @PreAuthorize("isAuthenticated()")
    public VoidReceiptResult voidReceipt(@PathVariable Long id, @RequestBody VoidReceiptRequestDTO request) {
        approvalService.authorise(Permission.DEBT_PAYMENT, request.approval());
        return receiptVoidService.voidReceipt(id, request.reason());
    }
}