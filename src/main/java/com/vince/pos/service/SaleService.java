package com.vince.pos.service;

import com.vince.pos.dto.SaleRequestDTO;
import com.vince.pos.model.*;
import com.vince.pos.repository.*;
import org.springframework.security.access.method.P;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class SaleService {

    private final SaleRepository saleRepository;
    private final SaleItemRepository saleItemRepository;
    private final ProductRepository productRepository;
    private final ProductBatchRepository productBatchRepository;
    private final ProductUnitRepository productUnitRepository;
    private final DebtRepository debtRepository;

    public SaleService(SaleRepository saleRepository,
                       SaleItemRepository saleItemRepository,
                       ProductRepository productRepository,
                       ProductBatchRepository productBatchRepository,
                       ProductUnitRepository productUnitRepository,
                       DebtRepository debtRepository) {
        this.saleRepository = saleRepository;
        this.saleItemRepository = saleItemRepository;
        this.productRepository = productRepository;
        this.productBatchRepository = productBatchRepository;
        this.productUnitRepository = productUnitRepository;
        this.debtRepository = debtRepository;
    }

    public List<Sale> getAll() {
        return saleRepository.findAll();
    }

    public Sale getById(Long id) {
        return saleRepository.findById(id).orElseThrow();
    }

    public Sale create(Sale sale) {
        return saleRepository.save(sale);
    }

    public Sale update(Long id, Sale updated) {
        Sale existing = getById(id);
        existing.setUser(updated.getUser());
        existing.setCustomer(updated.getCustomer());
        existing.setTotal(updated.getTotal());
        existing.setTax(updated.getTax());
        existing.setDiscount(updated.getDiscount());
        existing.setFinalAmount(updated.getFinalAmount());
        existing.setPaymentStatus(updated.getPaymentStatus());
        existing.setDate(updated.getDate());
        existing.setModified(true);
        existing.setPaymentTerm(updated.getPaymentTerm());
        return saleRepository.save(existing);
    }

    public void delete(Long id) {
        saleRepository.deleteById(id);
    }

    private ProductBatch deductStock(Long productId, int quantity) {
        List<ProductBatch> batches = productBatchRepository
                .findByProductIdAndQuantityRemainingGreaterThanOrderByPurchaseDateAsc(productId, 0);
        System.out.println("Batches found: " + batches.size() + " for product " + productId);
        int remaining = quantity;
        ProductBatch firstBatchUsed = null;

        for (ProductBatch batch : batches) {
            if (remaining <= 0) break;

            if (firstBatchUsed == null) firstBatchUsed =batch;

            int deduct = Math.min(remaining, batch.getQuantityRemaining());
            batch.setQuantityRemaining(batch.getQuantityRemaining() - deduct);
            productBatchRepository.save(batch);
            remaining -= deduct;
        }

        // Update total stock on product
        Product product = productRepository.findById(productId).orElseThrow();
        product.setStock(product.getStock() - quantity);
        productRepository.save(product);

        // Warn if stock goes negative (handles on frontend, but log it)
        if (product.getStock() < 0) {
            System.out.println("Warning: stock for product " + productId + " is negative");
        }

        return firstBatchUsed;
    }

    public Sale createWithItems(SaleRequestDTO request) {
        // Generate sale code
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfMonth = now.withDayOfMonth(1).toLocalDate().atStartOfDay();
        LocalDateTime startOfNextMonth = startOfMonth.plusMonths(1);

        String maxCode = saleRepository.getMaxSaleCodeThisMonth(startOfMonth, startOfNextMonth);
        int nextNumber = 1;
        if (maxCode != null) {
            String[] parts = maxCode.split("-");
            nextNumber = Integer.parseInt(parts[1]) + 1;
        }

        String saleCode = now.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd"))
                + "-" + String.format("%04d", nextNumber);

        request.getSale().setSaleCode(saleCode);

        Sale sale = saleRepository.save(request.getSale());

        for (SaleItem item : request.getItems()) {
            item.setSale(sale);

            int baseUnitsToDeduct = item.getQuantity();
            if (item.getProductUnit() != null && item.getProductUnit().getId() != null) {
                ProductUnit fullUnit = productUnitRepository.findById(item.getProductUnit().getId()).orElseThrow();
                baseUnitsToDeduct = item.getQuantity() * fullUnit.getConversionFactor();
                item.setProductUnit(fullUnit);
            }

            System.out.println("Product: " + item.getProduct().getId() + ", baseUnitsToDeduct: " + baseUnitsToDeduct);
            ProductBatch batchUsed = deductStock(item.getProduct().getId(), baseUnitsToDeduct);
            item.setBatch(batchUsed);
            saleItemRepository.save(item);
        }

        // auto create debt if not settled
        if (sale.getPaymentStatus() != PaymentStatus.SETTLED && sale.getCustomer() != null) {
            LocalDateTime dueDate = calculateDueDate(sale.getPaymentTerm());
            Debt debt = new Debt();
            debt.setSale(sale);
            debt.setCustomer(sale.getCustomer());
            debt.setAmountOwed(sale.getFinalAmount());
            debt.setAmountPaid(0);
            debt.setPaymentStatus(PaymentStatus.PENDING);
            debt.setDueDate(dueDate);
            debtRepository.save(debt);
        }

        return sale;
    }

    private LocalDateTime calculateDueDate(PaymentTerm term) {
        if (term == null || term == PaymentTerm.COD) return LocalDateTime.now();
        if (term == PaymentTerm.WEEKLY) return LocalDateTime.now().plusDays(7);
        if (term == PaymentTerm.MONTHLY) return LocalDateTime.now().plusDays(30);
        return LocalDateTime.now();
    }
}
