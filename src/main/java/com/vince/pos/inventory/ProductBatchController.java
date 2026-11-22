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

    @PostMapping
    public ProductBatch post(@RequestBody ProductBatch productBatch) {
        return productBatchService.create(productBatch);
    }

    @PutMapping("/{id}")
    public ProductBatch put(@PathVariable Long id, @RequestBody ProductBatch productBatch) {
        return productBatchService.update(id, productBatch);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        productBatchService.delete(id);
    }
}
