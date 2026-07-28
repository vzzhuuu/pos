package com.vince.pos.service;

import com.vince.pos.dto.PurchaseRequestDTO;
import com.vince.pos.exception.ValidationException;
import com.vince.pos.model.Product;
import com.vince.pos.model.ProductBatch;
import com.vince.pos.model.Purchase;
import com.vince.pos.model.PurchaseItem;
import com.vince.pos.repository.ProductBatchRepository;
import com.vince.pos.repository.ProductRepository;
import com.vince.pos.repository.PurchaseItemRepository;
import com.vince.pos.repository.PurchaseRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PurchaseService {

    private final PurchaseRepository purchaseRepository;
    private final PurchaseItemRepository purchaseItemRepository;
    private final ProductBatchRepository productBatchRepository;
    private final ProductRepository productRepository;

    public PurchaseService(PurchaseRepository purchaseRepository, PurchaseItemRepository purchaseItemRepository,
                           ProductBatchRepository productBatchRepository, ProductRepository productRepository) {
        this.purchaseRepository = purchaseRepository;
        this.purchaseItemRepository = purchaseItemRepository;
        this.productBatchRepository = productBatchRepository;
        this.productRepository = productRepository;
    }

    public List<Purchase> getAll() {
        return purchaseRepository.findAll();
    }

    public Purchase getById(Long id) {
        return purchaseRepository.findById(id).orElseThrow();
    }

    public Purchase create(Purchase purchase) {
        return purchaseRepository.save(purchase);
    }

    public Purchase createWithItems(PurchaseRequestDTO request) {
        for (PurchaseItem item : request.getItems()) {
            validatePurchaseItemData(item);
        }

        Purchase purchase = purchaseRepository.save(request.getPurchase());

        for (PurchaseItem item : request.getItems()) {
            item.setPurchase(purchase);
            purchaseItemRepository.save(item);

            // Create a new product batch
            ProductBatch batch = new ProductBatch();
            batch.setProduct(item.getProduct());
            batch.setSupplier(purchase.getSupplier());
            batch.setQuantity(item.getQuantity());
            batch.setQuantityRemaining(item.getQuantity());
            batch.setBuyPrice(item.getBuyPrice());
            batch.setPurchaseDate(purchase.getDate());
            batch.setExpiryDate(item.getExpiryDate());
            productBatchRepository.save(batch);

            // Update product stock
            Product product = productRepository.findById(item.getProduct().getId()).orElseThrow();
            product.setStock(product.getStock() + item.getQuantity());
            productRepository.save(product);
        }
        return purchase;
    }

    public Purchase update(Long id, Purchase updated) {
        Purchase existing = getById(id);
        existing.setSupplier(updated.getSupplier());
        existing.setUser(updated.getUser());
        existing.setTotalAmount(updated.getTotalAmount());
        existing.setDate(updated.getDate());
        return purchaseRepository.save(existing);
    }

    public void delete(Long id) {
        purchaseRepository.deleteById(id);
    }

    public void validatePurchaseItemData(PurchaseItem item) {
        if (item.getQuantity() <= 0)
            throw new ValidationException("Quantity must be greater than 0");
        if (item.getBuyPrice() <= 0)
            throw new ValidationException("Buy price cannot be negative");
    }
}
