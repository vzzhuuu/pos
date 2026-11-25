package com.vince.pos.catalog;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/product_units")
@PreAuthorize("hasAuthority('MANAGE_PRODUCTS')")
public class ProductUnitController {

    private final ProductUnitService productUnitService;

    public ProductUnitController(ProductUnitService productUnitService) {
        this.productUnitService = productUnitService;
    }

    @GetMapping
    public List<ProductUnit> getAll() {
        return productUnitService.getAll();
    }

    @GetMapping("/{id}")
    public ProductUnit getById(@PathVariable Long id) {
        return productUnitService.getById(id);
    }

    @PostMapping
    public ProductUnit post(@RequestBody ProductUnitRequestDTO request) {
        return productUnitService.create(request);
    }

    @PutMapping("/{id}")
    public ProductUnit put(@PathVariable Long id, @RequestBody ProductUnitRequestDTO request) {
        return productUnitService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        productUnitService.delete(id);
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/product/{productId}")
    public List<ProductUnit> getByProduct(@PathVariable Long productId) {
        return productUnitService.getByProductId(productId);
    }

    @GetMapping("/{id}/price")
    public BigDecimal getEffectivePrice(@PathVariable Long id, @RequestParam boolean wholesale) {
        ProductUnit unit = productUnitService.getById(id);
        return productUnitService.getEffectivePrice(unit, wholesale);
    }
}