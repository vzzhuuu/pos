package com.vince.pos.pharmacy;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/products/{productId}/pharmacy/compositions")
public class ProductCompositionController {

    private final ProductCompositionService service;

    public ProductCompositionController(ProductCompositionService service) {
        this.service = service;
    }

    @GetMapping
    public List<Composition> get(@PathVariable Long productId) {
        return service.list(productId);
    }

    @PutMapping
    @PreAuthorize("hasAuthority('MANAGE_PRODUCTS')")
    public List<Composition> put(@PathVariable Long productId,
                                 @RequestBody ProductCompositionsRequestDTO request) {
        return service.set(productId, request);
    }
}