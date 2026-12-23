package com.vince.pos.payments.supplierpayments;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/supplier-payments")
public class SupplierPaymentReadController {

    private final SupplierPaymentReadService readService;

    public SupplierPaymentReadController(SupplierPaymentReadService readService) {
        this.readService = readService;
    }

    @GetMapping("/by-payable/{payableId}")
    @PreAuthorize("isAuthenticated()")
    public List<PayablePaymentDTO> forPayable(@PathVariable Long payableId) {
        return readService.paymentsForPayable(payableId);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PAY_SUPPLIERS')")
    public SupplierPaymentDetailDTO detail(@PathVariable Long id) {
        return readService.detail(id);
    }
}