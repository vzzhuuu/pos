package com.vince.pos.controller;

import com.vince.pos.model.ProductUnit;
import com.vince.pos.service.ProductUnitService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/product_units")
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
    public ProductUnit post(@RequestBody ProductUnit productUnit) {
        return productUnitService.create(productUnit);
    }

    @PutMapping("/{id}")
    public ProductUnit put(@PathVariable Long id, @RequestBody ProductUnit productUnit) {
        return productUnitService.update(id, productUnit);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        productUnitService.delete(id);
    }
}
