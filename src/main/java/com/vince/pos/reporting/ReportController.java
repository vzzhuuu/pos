package com.vince.pos.reporting;

import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.purchasing.PurchaseItem;
import com.vince.pos.sales.Sale;
import com.vince.pos.sales.SaleItem;
import com.vince.pos.purchasing.PurchaseItemRepository;
import com.vince.pos.sales.SaleRepository;
import com.vince.pos.sales.SaleItemRepository;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.Money;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reports")
@PreAuthorize("hasAuthority('VIEW_REPORTS')")
public class ReportController {

    private final SaleRepository saleRepository;
    private final SaleItemRepository saleItemRepository;
    private final PurchaseItemRepository purchaseItemRepository;

    public ReportController(SaleRepository saleRepository,
                            SaleItemRepository saleItemRepository,
                            PurchaseItemRepository purchaseItemRepository) {
        this.saleRepository = saleRepository;
        this.saleItemRepository = saleItemRepository;
        this.purchaseItemRepository = purchaseItemRepository;
    }

    @GetMapping("/sales")
    public List<Sale> getSalesByPeriod(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return saleRepository.findByDateBetweenAndStatus(start, end, DocumentStatus.POSTED);
    }

    @GetMapping("/by-product")
    public List<Object[]> getSalesByProduct(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
                return saleItemRepository.getSalesByProduct(start, end);
    }

    @GetMapping("/by-customer")
    public List<Object[]> getSalesByCustomer(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return saleRepository.getSalesByCustomer(start, end);
    }

    @GetMapping("/filtered")
    public List<SaleItem> getFilteredSaleItems(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) Boolean isTaxed,
            @RequestParam(required = false) PaymentStatus paymentStatus) {
        return saleItemRepository.getFilteredSaleItemsFull(start, end, customerId, productId, categoryId, supplierId, isTaxed, paymentStatus);
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/price-history")
    public List<SaleItem> getPriceHistory(
            @RequestParam Long productId,
            @RequestParam Long customerId) {
        return saleItemRepository.getPriceHistoryByProductAndCustomer(productId, customerId)
                .stream()
                .limit(5)
                .toList();
    }

    @GetMapping("/purchase-price-history")
    public List<PurchaseItem> getPurchasePriceHistory(
            @RequestParam Long productId,
            @RequestParam Long supplierId) {
        return purchaseItemRepository.getPriceHistoryByProductAndSupplier(productId, supplierId)
                .stream()
                .limit(5)
                .toList();
    }

    @GetMapping("/filtered-sales")
    public List<Sale> getFilteredSales(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) PaymentStatus paymentStatus) {
        return saleRepository.getFilteredSales(start, end, customerId, paymentStatus);
    }

    @PreAuthorize("hasAuthority('VIEW_COST')")
    @GetMapping("/profit-by-product")
    public List<Map<String, Object>> getProfitByProduct(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {

        List<Object[]> rows = saleItemRepository.getProfitByProduct(start, end);
        List<Map<String, Object>> result = new ArrayList<>();

        for (Object[] row : rows) {
            Map<String, Object> item = new HashMap<>();
            BigDecimal revenue = Money.of(row[2]);
            BigDecimal cost = Money.round(Money.of(row[3]));
            item.put("productName", row[0]);
            item.put("quantitySold", row[1]);
            item.put("revenue", revenue);
            item.put("cost", cost);
            item.put("profit", revenue.subtract(cost));
            result.add(item);
        }

        return result;
    }
}
