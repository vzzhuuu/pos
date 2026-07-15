package com.vince.pos.controller;

import com.vince.pos.model.Debt;
import com.vince.pos.service.DebtService;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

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

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Debt post(@RequestBody Debt debt) {
        return debtService.create(debt);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Debt put(@PathVariable Long id, @RequestBody Debt debt) {
        return debtService.update(id, debt);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(@PathVariable Long id) {
        debtService.delete(id);
    }
}
