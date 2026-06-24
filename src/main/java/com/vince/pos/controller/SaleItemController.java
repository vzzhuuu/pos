package com.vince.pos.controller;

import com.vince.pos.model.SaleItem;
import com.vince.pos.service.SaleItemService;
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

    @PostMapping
    public SaleItem post(@RequestBody SaleItem saleItem) {
        return saleItemService.create(saleItem);
    }

    @PutMapping("/{id}")
    public SaleItem put(@PathVariable Long id, @RequestBody SaleItem saleItem) {
        return saleItemService.update(id, saleItem);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        saleItemService.delete(id);
    }
}
