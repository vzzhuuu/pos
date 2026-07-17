package com.vince.pos.controller;

import com.vince.pos.repository.SaleItemRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/analytics")
@PreAuthorize("hasRole('ADMIN')")
public class AnalyticsController {

    private final SaleItemRepository saleItemRepository;

    public AnalyticsController(SaleItemRepository saleItemRepository) {
        this.saleItemRepository = saleItemRepository;
    }

    @GetMapping("/summary")
    public Map<String, Object> getSummary(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {

        List<Object[]> rows = saleItemRepository.getProfitByProduct(start, end);

        double totalRevenue = 0;
        double totalCost = 0;
        int totalQuantity = 0;

        for (Object[] row : rows) {
            totalQuantity += ((Number) row[1]).intValue();
            totalRevenue += ((Number) row[2]).doubleValue();
            totalCost += ((Number) row[3]).doubleValue();
        }

        double totalProfit = totalRevenue - totalCost;
        double profitMargin = totalRevenue > 0 ? (totalProfit / totalRevenue) * 100 : 0;

        Map<String, Object> result = new HashMap<>();
        result.put("totalRevenue", totalRevenue);
        result.put("totalCost", totalCost);
        result.put("totalProfit", totalProfit);
        result.put("profitMargin", profitMargin);
        result.put("totalQuantitySold", totalQuantity);

        return result;
    }

    @GetMapping("/profit-by-category")
    public List<Map<String, Object>> getProfitByCategory(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return buildProfitList(saleItemRepository.getProfitByCategory(start, end), "categoryName");
    }

    @GetMapping("/profit-by-customer")
    public List<Map<String, Object>> getProfitByCustomer(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return buildProfitList(saleItemRepository.getProfitByCustomer(start, end), "customerName");
    }

    private List<Map<String, Object>> buildProfitList(List<Object[]> rows, String labelKey) {
        List<Map<String, Object>> result = new java.util.ArrayList<>();
        for (Object[] row : rows) {
            Map<String, Object> item = new HashMap<>();
            double revenue = ((Number) row[2]).doubleValue();
            double cost = ((Number) row[3]).doubleValue();
            item.put(labelKey, row[0]);
            item.put("quantitySold", row[1]);
            item.put("revenue", revenue);
            item.put("cost", cost);
            item.put("profit", revenue - cost);
            result.add(item);
        }
        return result;
    }
}
