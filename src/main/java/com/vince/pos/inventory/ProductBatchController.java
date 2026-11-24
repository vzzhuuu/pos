package com.vince.pos.inventory;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@PreAuthorize("hasAuthority('MANAGE_PRODUCTS')")
@RequestMapping("/api/product_batches")
public class ProductBatchController {

    private final ProductBatchService productBatchService;

    public ProductBatchController(ProductBatchService productBatchService) {
        this.productBatchService = productBatchService;
    }

    @GetMapping
    public List<ProductBatch> getAll() {
        return productBatchService.getAll();
    }

    @GetMapping("/{id}")
    public ProductBatch getById(@PathVariable Long id) {
        return productBatchService.getById(id);
    }
}