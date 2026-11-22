package com.vince.pos.sales;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/debts")
public class DebtController {

    private final DebtService debtService;

    public DebtController(DebtService debtService) {
        this.debtService = debtService;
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
    @PreAuthorize("hasAuthority('DEBT_PAYMENT')")
    public Debt pay(@PathVariable Long id, @RequestBody DebtPaymentRequestDTO request) {
        return debtService.recordPayment(id, request.getAmount());
    }
}