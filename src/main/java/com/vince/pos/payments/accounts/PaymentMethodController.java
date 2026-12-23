package com.vince.pos.payments.accounts;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/payment-methods")
public class PaymentMethodController {

    private final PaymentMethodRepository repository;

    public PaymentMethodController(PaymentMethodRepository repository) {
        this.repository = repository;
    }

    /** Active methods. With ?direction=IN or OUT, only those that can be used that way. */
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public List<PaymentMethod> getActive(@RequestParam(required = false) PaymentDirection direction) {
        return repository.findByActiveTrueOrderByIdAsc().stream()
                .filter(method -> direction == null || method.usableFor(direction))
                .toList();
    }
}