package com.vince.pos.reporting;

import com.vince.pos.payments.debts.Debt;
import com.vince.pos.payments.debts.DebtRepository;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.sales.*;
import com.vince.pos.purchasing.PurchaseItemRepository;
import com.vince.pos.salesrules.PendingUnits;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.Money;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/analytics")
@PreAuthorize("hasAuthority('VIEW_REPORTS')")
public class AnalyticsController {

    private final SaleItemRepository saleItemRepository;
    private final SaleRepository saleRepository;
    private final DebtRepository debtRepository;
    private final PurchaseItemRepository purchaseItemRepository;
    private final SaleItemAllocationRepository saleItemAllocationRepository;

    public AnalyticsController(SaleItemRepository saleItemRepository, SaleRepository saleRepository,
                               DebtRepository debtRepository, PurchaseItemRepository purchaseItemRepository,
                               SaleItemAllocationRepository saleItemAllocationRepository) {
        this.saleItemRepository = saleItemRepository;
        this.saleRepository = saleRepository;
        this.debtRepository = debtRepository;
        this.purchaseItemRepository = purchaseItemRepository;
        this.saleItemAllocationRepository = saleItemAllocationRepository;
    }

    @PreAuthorize("hasAuthority('VIEW_COST')")
    @GetMapping("/summary")
    public Map<String, Object> getSummary(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {

        List<Object[]> rows = saleItemRepository.getProfitByProduct(start, end);

        BigDecimal totalRevenue = BigDecimal.ZERO;
        BigDecimal totalCost = BigDecimal.ZERO;
        int totalQuantity = 0;

        for (Object[] row : rows) {
            totalQuantity += ((Number) row[1]).intValue();
            totalRevenue = totalRevenue.add(Money.of(row[2]));
            totalCost = totalCost.add(Money.round(Money.of(row[3])));
        }

        long costPendingUnits = PendingUnits.byId(
                        saleItemAllocationRepository.getPendingUnitsByProduct(start, end))
                .values().stream().mapToLong(Long::longValue).sum();

        BigDecimal totalProfit = totalRevenue.subtract(totalCost);
        BigDecimal profitMargin = totalRevenue.signum() > 0
                ? totalProfit.multiply(BigDecimal.valueOf(100)).divide(totalRevenue, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        Map<String, Object> result = new HashMap<>();
        result.put("totalRevenue", totalRevenue);
        result.put("totalCost", totalCost);
        result.put("totalProfit", totalProfit);
        result.put("profitMargin", profitMargin);
        result.put("totalQuantitySold", totalQuantity);
        result.put("costPendingUnits", costPendingUnits);
        result.put("profitIsIncomplete", costPendingUnits > 0);   // some units have no cost yet, so profit is overstated

        return result;
    }

    @PreAuthorize("hasAuthority('VIEW_COST')")
    @GetMapping("/profit-by-category")
    public List<Map<String, Object>> getProfitByCategory(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return buildProfitList(saleItemRepository.getProfitByCategory(start, end), "categoryName",
                PendingUnits.byId(saleItemAllocationRepository.getPendingUnitsByCategory(start, end)));
    }

    @PreAuthorize("hasAuthority('VIEW_COST')")
    @GetMapping("/profit-by-customer")
    public List<Map<String, Object>> getProfitByCustomer(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return buildProfitList(saleItemRepository.getProfitByCustomer(start, end), "customerName",
                PendingUnits.byId(saleItemAllocationRepository.getPendingUnitsByCustomer(start, end)));
    }

    private List<Map<String, Object>> buildProfitList(List<Object[]> rows, String labelKey,
                                                      Map<Long, Long> pendingById) {
        List<Map<String, Object>> result = new java.util.ArrayList<>();
        for (Object[] row : rows) {
            Map<String, Object> item = new HashMap<>();
            BigDecimal revenue = Money.of(row[2]);
            BigDecimal cost = Money.round(Money.of(row[3]));
            item.put(labelKey, row[0]);
            item.put("quantitySold", row[1]);
            item.put("revenue", revenue);
            item.put("cost", cost);
            item.put("profit", revenue.subtract(cost));
            item.put("costPendingUnits", row[4] == null ? 0L
                    : pendingById.getOrDefault(((Number) row[4]).longValue(), 0L));
            result.add(item);
        }
        return result;
    }

    @GetMapping("/debt-aging")
    public Map<String, Object> getDebtAging() {
        List<Debt> allDebts = debtRepository.findByPaymentStatusNot(PaymentStatus.SETTLED);
        LocalDateTime now = LocalDateTime.now();

        Map<String, List<Debt>> buckets = new HashMap<>();
        buckets.put("current", new java.util.ArrayList<>());
        buckets.put("0-30", new java.util.ArrayList<>());
        buckets.put("30-60", new java.util.ArrayList<>());
        buckets.put("60-90", new java.util.ArrayList<>());
        buckets.put("90+", new java.util.ArrayList<>());

        for (Debt debt : allDebts) {
            if (debt.getDueDate() == null) continue;
            long daysOverdue = java.time.temporal.ChronoUnit.DAYS.between(debt.getDueDate(), now);

            if (daysOverdue < 0) buckets.get("current").add(debt);
            else if (daysOverdue <= 30) buckets.get("0-30").add(debt);
            else if (daysOverdue <= 60) buckets.get("30-60").add(debt);
            else if (daysOverdue <= 90) buckets.get("60-90").add(debt);
            else buckets.get("90+").add(debt);
        }

        Map<String, Object> result = new HashMap<>();
        for (Map.Entry<String, List<Debt>> entry : buckets.entrySet()) {
            BigDecimal total = entry.getValue().stream()
                    .map(Debt::getAmountOwed)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);            Map<String, Object> bucketInfo = new HashMap<>();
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

    @PreAuthorize("hasAuthority('VIEW_COST')")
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

        List<Sale> sales = saleRepository.findByDateBetweenAndStatus(start, end, DocumentStatus.POSTED);
        BigDecimal totalTax = sales.stream()
                .map(Sale::getTax)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<String, Object> result = new HashMap<>();
        result.put("totalTaxCollected", totalTax);
        result.put("salesCount", sales.size());

        return result;
    }
}
