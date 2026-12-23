package com.vince.pos.pharmacy;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/products/{productId}/pharmacy")
public class PharmacyProductController {

    private final PharmacyProductService service;

    public PharmacyProductController(PharmacyProductService service) {
        this.service = service;
    }

    @GetMapping
    public PharmacyProductDTO get(@PathVariable Long productId) {
        return service.get(productId);
    }

    @PutMapping
    @PreAuthorize("hasAuthority('MANAGE_PRODUCTS')")
    public PharmacyProductDTO put(@PathVariable Long productId, @RequestBody PharmacyProductDTO request) {
        return service.set(productId, request);
    }
}