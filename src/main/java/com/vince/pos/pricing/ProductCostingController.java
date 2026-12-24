package com.vince.pos.pricing;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/products/{productId}/costing")
public class ProductCostingController {

    private final ProductCostingService service;

    public ProductCostingController(ProductCostingService service) {
        this.service = service;
    }

    // Cost is only for people allowed to see it
    @GetMapping
    @PreAuthorize("hasAuthority('VIEW_COST')")
    public ProductCostingDTO get(@PathVariable Long productId) {
        return service.costing(productId);
    }
}