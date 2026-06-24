package com.vince.pos.controller;

import com.vince.pos.model.SaleAdjustment;
import com.vince.pos.service.SaleAdjustmentService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/sale_adjustments")
public class SaleAdjustmentController {
    private final SaleAdjustmentService saleAdjustmentService;

    public SaleAdjustmentController(SaleAdjustmentService saleAdjustmentService) {
        this.saleAdjustmentService = saleAdjustmentService;
    }

    @GetMapping
    public List<SaleAdjustment> getAll() {
        return saleAdjustmentService.getAll();
    }

    @GetMapping("/{id}")
    public SaleAdjustment getById(@PathVariable Long id) {
        return saleAdjustmentService.getById(id);
    }

    @PostMapping
    public SaleAdjustment post(@RequestBody SaleAdjustment saleAdjustment) {
        return saleAdjustmentService.create(saleAdjustment);
    }

    @PutMapping("/{id}")
    public SaleAdjustment put(@PathVariable Long id, @RequestBody SaleAdjustment saleAdjustment) {
        return saleAdjustmentService.update(id, saleAdjustment);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        saleAdjustmentService.delete(id);
    }
}
