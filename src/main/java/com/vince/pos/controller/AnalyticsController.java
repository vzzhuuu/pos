package com.vince.pos.controller;

import com.vince.pos.repository.DebtRepository;
import com.vince.pos.repository.PurchaseItemRepository;
import com.vince.pos.repository.SaleItemRepository;
import com.vince.pos.repository.SaleRepository;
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
    private final SaleRepository saleRepository;
    private final DebtRepository debtRepository;
    private final PurchaseItemRepository purchaseItemRepository;

    public AnalyticsController(SaleItemRepository saleItemRepository, SaleRepository saleRepository,
                               DebtRepository debtRepository, PurchaseItemRepository purchaseItemRepository) {
        this.saleItemRepository = saleItemRepository;
        this.saleRepository = saleRepository;
        this.debtRepository = debtRepository;
        this.purchaseItemRepository = purchaseItemRepository;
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

    @GetMapping("/debt-aging")
    public Map<String, Object> getDebtAging() {
        List<com.vince.pos.model.Debt> allDebts = debtRepository.findByPaymentStatusNot(com.vince.pos.model.PaymentStatus.SETTLED);
        LocalDateTime now = LocalDateTime.now();

        Map<String, List<com.vince.pos.model.Debt>> buckets = new HashMap<>();
        buckets.put("current", new java.util.ArrayList<>());
        buckets.put("0-30", new java.util.ArrayList<>());
        buckets.put("30-60", new java.util.ArrayList<>());
        buckets.put("60-90", new java.util.ArrayList<>());
        buckets.put("90+", new java.util.ArrayList<>());

        for (com.vince.pos.model.Debt debt : allDebts) {
            if (debt.getDueDate() == null) continue;
            long daysOverdue = java.time.temporal.ChronoUnit.DAYS.between(debt.getDueDate(), now);

            if (daysOverdue < 0) buckets.get("current").add(debt);
            else if (daysOverdue <= 30) buckets.get("0-30").add(debt);
            else if (daysOverdue <= 60) buckets.get("30-60").add(debt);
            else if (daysOverdue <= 90) buckets.get("60-90").add(debt);
            else buckets.get("90+").add(debt);
        }

        Map<String, Object> result = new HashMap<>();
        for (Map.Entry<String, List<com.vince.pos.model.Debt>> entry : buckets.entrySet()) {
            double total = entry.getValue().stream().mapToDouble(com.vince.pos.model.Debt::getAmountOwed).sum();
            Map<String, Object> bucketInfo = new HashMap<>();
            bucketInfo.put("count", entry.getValue().size());
            bucketInfo.put("totalOwed", total);
            bucketInfo.put("debts", entry.getValue());
            result.put(entry.getKey(), bucketInfo);
        }

        return result;
    }

    @GetMapping("/slow-moving")
    public List<Map<String, Object>> getSlowMovingProducts(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end,
            @RequestParam(defaultValue = "5") int threshold) {

        List<Object[]> rows = saleItemRepository.getProductSalesVolume(start, end);
        List<Map<String, Object>> result = new java.util.ArrayList<>();

        for (Object[] row : rows) {
            int qtySold = ((Number) row[2]).intValue();
            if (qtySold <= threshold) {
                Map<String, Object> item = new HashMap<>();
                item.put("productId", row[0]);
                item.put("productName", row[1]);
                item.put("quantitySold", qtySold);
                result.add(item);
            }
        }

        return result;
    }

    @GetMapping("/purchase-price-trend")
    public List<Map<String, Object>> getPurchasePriceTrend(@RequestParam Long productId) {
        List<Object[]> rows = purchaseItemRepository.getPurchasePriceHistory(productId);
        List<Map<String, Object>> result = new java.util.ArrayList<>();

        for (Object[] row : rows) {
            Map<String, Object> item = new HashMap<>();
            item.put("productName", row[0]);
            item.put("supplierName", row[1]);
            item.put("buyPrice", row[2]);
            item.put("purchaseDate", row[3]);
            result.add(item);
        }

        return result;
    }

    @GetMapping("/tax-collected")
    public Map<String, Object> getTaxCollected(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {

        List<com.vince.pos.model.Sale> sales = saleRepository.findByDateBetween(start, end);
        double totalTax = sales.stream().mapToDouble(com.vince.pos.model.Sale::getTax).sum();

        Map<String, Object> result = new HashMap<>();
        result.put("totalTaxCollected", totalTax);
        result.put("salesCount", sales.size());

        return result;
    }
}
