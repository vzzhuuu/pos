package com.vince.pos.reporting;

import com.vince.pos.inventory.ProductBatch;
import com.vince.pos.inventory.ProductBatchRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

@RestController
@RequestMapping("/api/stock")
@PreAuthorize("hasAuthority('VIEW_REPORTS')")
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

    // The batch a sale would take from first: earliest expiry that can still be sold.
    // Open to anyone signed in because the sale screen uses it.
    @GetMapping("/next-expiry")
    @PreAuthorize("isAuthenticated()")
    public NextExpiryDTO nextExpiry(@RequestParam Long productId) {
        List<ProductBatch> batches =
                productBatchRepository.findSellableBatchesFefo(productId, LocalDateTime.now());
        return new NextExpiryDTO(batches.isEmpty() ? null : batches.get(0).getExpiryDate());
    }

    @GetMapping("/valuation")
    @PreAuthorize("hasAuthority('VIEW_COST')")
    public Map<String, Object> getStockValuation() {
        List<ProductBatch> batches = productBatchRepository.findAll();
        BigDecimal totalValue = batches.stream()
                .map(b -> b.getBuyPrice().multiply(BigDecimal.valueOf(b.getQuantityRemaining())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<String, Object> result = new HashMap<>();
        result.put("totalValue", totalValue);
        result.put("totalBatches", batches.size());
        return result;
    }
}
