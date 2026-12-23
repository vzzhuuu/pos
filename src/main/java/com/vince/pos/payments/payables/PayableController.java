package com.vince.pos.payments.payables;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/payables")
public class PayableController {

    private final PayableService payableService;

    public PayableController(PayableService payableService) {
        this.payableService = payableService;
    }

    @GetMapping("/suppliers")
    @PreAuthorize("isAuthenticated()")
    public List<OpenSupplierDTO> suppliers() {
        return payableService.suppliersWeOwe();
    }

    @GetMapping("/invoices")
    @PreAuthorize("isAuthenticated()")
    public List<OpenPayableDTO> invoices(@RequestParam Long supplierId) {
        return payableService.openPayables(supplierId);
    }
}