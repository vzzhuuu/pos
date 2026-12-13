package com.vince.pos.payments.receipts;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/receipts")
public class ReceiptDetailController {

    private final ReceiptDetailService detailService;

    public ReceiptDetailController(ReceiptDetailService detailService) {
        this.detailService = detailService;
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('DEBT_PAYMENT')")
    public ReceiptDetailDTO detail(@PathVariable Long id) {
        return detailService.detail(id);
    }
}