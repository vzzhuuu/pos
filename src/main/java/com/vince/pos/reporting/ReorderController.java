package com.vince.pos.reporting;

import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.sales.SaleItemRepository;
import com.vince.pos.settings.SettingsRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/reorder")
@PreAuthorize("hasAuthority('VIEW_REPORTS')")
public class ReorderController {

    private final ProductRepository productRepository;
    private final SaleItemRepository saleItemRepository;
    private final SettingsRepository settingsRepository;

    public ReorderController(ProductRepository productRepository,
                             SaleItemRepository saleItemRepository,
                             SettingsRepository settingsRepository) {
        this.productRepository = productRepository;
        this.saleItemRepository = saleItemRepository;
        this.settingsRepository = settingsRepository;
    }

    @GetMapping("/alerts")
    public List<Map<String, Object>> getReorderAlerts() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime threeMonthsAgo = now.minusMonths(3);
        LocalDateTime twoWeeksAgo = now.minusWeeks(2);

        List<Object[]> longTermSales = saleItemRepository.getQuantitySoldByProduct(threeMonthsAgo, now);
        List<Object[]> recentSales = saleItemRepository.getQuantitySoldByProduct(twoWeeksAgo, now);

        Map<Long, Integer> longTermMap = new HashMap<>();
        for (Object[] row : longTermSales) {
            longTermMap.put((Long) row[0], ((Number) row[1]).intValue());
        }

        Map<Long, Integer> recentMap = new HashMap<>();
        for (Object[] row : recentSales) {
            recentMap.put((Long) row[0], ((Number) row[1]).intValue());
        }

        int bufferDays = settingsRepository.findAll().isEmpty() ? 2
                : settingsRepository.findAll().get(0).getReorderBufferDays();

        List<Map<String, Object>> alerts = new ArrayList<>();

        for (Product product : productRepository.findAll()) {
            int longTermQty = longTermMap.getOrDefault(product.getId(), 0);
            int recentQty = recentMap.getOrDefault(product.getId(), 0);

            double avgMonthlyDemand = longTermQty / 3.0;
            double avgDailyDemandRecent = recentQty / 14.0;

            if (avgDailyDemandRecent <= 0) continue;

            double daysUntilStockout = product.getStock() / avgDailyDemandRecent;
            int effectiveLeadTime = product.getLeadTime() + bufferDays;

            if (daysUntilStockout <= effectiveLeadTime) {
                Map<String, Object> alert = new HashMap<>();
                alert.put("productId", product.getId());
                alert.put("productName", product.getName());
                alert.put("currentStock", product.getStock());
                alert.put("daysUntilStockout", Math.round(daysUntilStockout));
                alert.put("suggestedReorderQty", Math.round(avgMonthlyDemand));
                alerts.add(alert);
            }
        }

        return alerts;
    }
}