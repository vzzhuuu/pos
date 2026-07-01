package com.vince.pos.controller;

import com.vince.pos.model.PaymentStatus;
import com.vince.pos.model.PurchaseItem;
import com.vince.pos.model.Sale;
import com.vince.pos.model.SaleItem;
import com.vince.pos.repository.PurchaseItemRepository;
import com.vince.pos.repository.SaleRepository;
import com.vince.pos.repository.SaleItemRepository;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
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
        return saleRepository.findByDateBetween(start, end);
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
            @RequestParam(required = false) PaymentStatus paymentStatus) {
        return saleItemRepository.getFilteredSaleItems(start, end, customerId, productId, categoryId, paymentStatus);
    }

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
}
