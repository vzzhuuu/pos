package com.vince.pos.inventory;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@PreAuthorize("hasAuthority('ADJUST_STOCK')")
@RequestMapping("/api/stock_adjustments")
public class StockAdjustmentController {

    private final StockAdjustmentService stockAdjustmentService;

    public StockAdjustmentController(StockAdjustmentService stockAdjustmentService) {
        this.stockAdjustmentService = stockAdjustmentService;
    }

    @GetMapping
    public List<StockAdjustment> getAll() {
        return stockAdjustmentService.getAll();
    }

    @GetMapping("/{id}")
    public StockAdjustment getById(@PathVariable Long id) {
        return stockAdjustmentService.getById(id);
    }

    @PostMapping
    public StockAdjustment post(@RequestBody StockAdjustment stockAdjustment) {
        return stockAdjustmentService.create(stockAdjustment);
    }

    @PutMapping("/{id}")
    public StockAdjustment put(@PathVariable Long id, @RequestBody StockAdjustment stockAdjustment) {
        return stockAdjustmentService.update(id, stockAdjustment);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        stockAdjustmentService.delete(id);
    }
}
