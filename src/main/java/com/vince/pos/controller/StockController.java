package com.vince.pos.controller;

import com.vince.pos.inventory.ProductBatch;
import com.vince.pos.inventory.ProductBatchRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

@RestController
@RequestMapping("/api/stock")
@PreAuthorize("hasRole('ADMIN')")
public class StockController {

    private final ProductBatchRepository productBatchRepository;

    public StockController(ProductBatchRepository productBatchRepository) {
        this.productBatchRepository = productBatchRepository;
    }

    @GetMapping("/expiring")
    public List<ProductBatch> getExpiringBatches(@RequestParam(defaultValue = "30") int days) {
        LocalDateTime cutoff = LocalDateTime.now().plusDays(days);
        return productBatchRepository.findByExpiryDateBeforeAndQuantityRemainingGreaterThan(cutoff, 0);
    }

    @GetMapping("/valuation")
    public Map<String, Object> getStockValuation() {
        List<ProductBatch> batches = productBatchRepository.findAll();
        double totalValue = batches.stream()
                .mapToDouble(b -> b.getQuantityRemaining() * b.getBuyPrice())
                .sum();

        Map<String, Object> result = new HashMap<>();
        result.put("totalValue", totalValue);
        result.put("totalBatches", batches.size());
        return result;
    }
}
