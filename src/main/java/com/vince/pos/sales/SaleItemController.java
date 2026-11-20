package com.vince.pos.sales;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/sale_items")
public class SaleItemController {

    private final SaleItemService saleItemService;

    public SaleItemController(SaleItemService saleItemService) {
        this.saleItemService = saleItemService;
    }

    @GetMapping
    public List<SaleItem> getAll() {
        return saleItemService.getAll();
    }

    @GetMapping("/{id}")
    public SaleItem getById(@PathVariable Long id) {
        return saleItemService.getById(id);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public SaleItem post(@RequestBody SaleItem saleItem) {
        return saleItemService.create(saleItem);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public SaleItem put(@PathVariable Long id, @RequestBody SaleItem saleItem) {
        return saleItemService.update(id, saleItem);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        saleItemService.delete(id);
    }
}
