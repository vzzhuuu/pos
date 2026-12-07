package com.vince.pos.inventory;

import com.vince.pos.shared.PageResponse;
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

    @GetMapping("/history")
    public PageResponse<StockAdjustmentHistoryDTO> history(@RequestParam Long productId,
                                                           @RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "20") int size) {
        return stockAdjustmentService.history(productId, page, size);
    }

    @GetMapping("/batches")
    public List<ProductBatch> batches(@RequestParam Long productId) {
        return stockAdjustmentService.getBatchesToAdjust(productId);
    }

    @PostMapping
    public StockAdjustment adjust(@RequestBody StockAdjustmentRequestDTO request) {
        return stockAdjustmentService.adjust(request);
    }
}