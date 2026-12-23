package com.vince.pos.partners;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/suppliers/{supplierId}/bank-accounts")
public class SupplierBankAccountController {

    private final SupplierBankAccountService service;

    public SupplierBankAccountController(SupplierBankAccountService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public List<SupplierBankAccount> get(@PathVariable Long supplierId,
                                         @RequestParam(defaultValue = "false") boolean activeOnly) {
        return activeOnly ? service.getActive(supplierId) : service.getAll(supplierId);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('MANAGE_SUPPLIERS')")
    public SupplierBankAccount post(@PathVariable Long supplierId,
                                    @RequestBody SupplierBankAccountRequestDTO request) {
        return service.add(supplierId, request);
    }

    @PutMapping("/{accountId}")
    @PreAuthorize("hasAuthority('MANAGE_SUPPLIERS')")
    public SupplierBankAccount put(@PathVariable Long supplierId, @PathVariable Long accountId,
                                   @RequestBody SupplierBankAccountRequestDTO request) {
        return service.update(supplierId, accountId, request);
    }
}