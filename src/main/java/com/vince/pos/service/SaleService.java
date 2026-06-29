package com.vince.pos.service;

import com.vince.pos.dto.SaleRequestDTO;
import com.vince.pos.model.Product;
import com.vince.pos.model.ProductBatch;
import com.vince.pos.model.Sale;
import com.vince.pos.model.SaleItem;
import com.vince.pos.repository.ProductBatchRepository;
import com.vince.pos.repository.ProductRepository;
import com.vince.pos.repository.SaleItemRepository;
import com.vince.pos.repository.SaleRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class SaleService {

    private final SaleRepository saleRepository;
    private final SaleItemRepository saleItemRepository;
    private final ProductRepository productRepository;
    private final ProductBatchRepository productBatchRepository;

    public SaleService(SaleRepository saleRepository,
                       SaleItemRepository saleItemRepository,
                       ProductRepository productRepository,
                       ProductBatchRepository productBatchRepository) {
        this.saleRepository = saleRepository;
        this.saleItemRepository = saleItemRepository;
        this.productRepository = productRepository;
        this.productBatchRepository = productBatchRepository;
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

    private void deductStock(Long productId, int quantity) {
        List<ProductBatch> batches = productBatchRepository
                .findByProductIdAndQuantityRemainingGreaterThanOrderByPurchaseDateAsc(productId, 0);

        int remaining = quantity;

        for (ProductBatch batch : batches) {
            if (remaining <= 0) break;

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
            saleItemRepository.save(item);
            deductStock(item.getProduct().getId(), item.getQuantity());
        }

        return sale;
    }
}
