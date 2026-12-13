package com.vince.pos.payments.accounts;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/payment-accounts")
public class PaymentAccountController {

    private final PaymentAccountService service;

    public PaymentAccountController(PaymentAccountService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public List<PaymentAccount> getActive() {
        return service.getActive();
    }

    @GetMapping("/all")
    @PreAuthorize("hasAuthority('MANAGE_SETTINGS')")
    public List<PaymentAccount> getAll() {
        return service.getAll();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('MANAGE_SETTINGS')")
    public PaymentAccount post(@RequestBody PaymentAccountRequestDTO request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('MANAGE_SETTINGS')")
    public PaymentAccount put(@PathVariable Long id, @RequestBody PaymentAccountRequestDTO request) {
        return service.update(id, request);
    }
}