package com.vince.pos.purchasing;

import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.catalog.ProductUnit;
import com.vince.pos.catalog.ProductUnitRepository;
import com.vince.pos.inventory.*;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class PurchaseService {

    private final PurchaseRepository purchaseRepository;
    private final PurchaseItemRepository purchaseItemRepository;
    private final ProductBatchRepository productBatchRepository;
    private final ProductRepository productRepository;
    private final ProductUnitRepository productUnitRepository;
    private final InventoryMovementRepository inventoryMovementRepository;

    public PurchaseService(PurchaseRepository purchaseRepository, PurchaseItemRepository purchaseItemRepository,
                           ProductBatchRepository productBatchRepository, ProductRepository productRepository,
                           ProductUnitRepository productUnitRepository, InventoryMovementRepository inventoryMovementRepository) {
        this.purchaseRepository = purchaseRepository;
        this.purchaseItemRepository = purchaseItemRepository;
        this.productBatchRepository = productBatchRepository;
        this.productRepository = productRepository;
        this.productUnitRepository = productUnitRepository;
        this.inventoryMovementRepository = inventoryMovementRepository;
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

    @Transactional
    public Purchase createWithItems(PurchaseRequestDTO request) {
        for (PurchaseItem item : request.getItems()) {
            validatePurchaseItemData(item);
        }

        Purchase purchase = purchaseRepository.save(request.getPurchase());

        for (PurchaseItem item : request.getItems()) {
            item.setPurchase(purchase);

            int baseUnitsQuantity = item.getQuantity();
            int conversionFactor = 1;
            if (item.getProductUnit() != null && item.getProductUnit().getId() != null) {
                ProductUnit fullUnit = productUnitRepository.findById(item.getProductUnit().getId()).orElseThrow();
                conversionFactor = fullUnit.getConversionFactor();
                baseUnitsQuantity = item.getQuantity() * conversionFactor;
                item.setProductUnit(fullUnit);
            }

            purchaseItemRepository.save(item);

            // Create a new product batch
            ProductBatch batch = new ProductBatch();
            batch.setProduct(item.getProduct());
            batch.setSupplier(purchase.getSupplier());
            batch.setPurchaseItem(item);
            batch.setQuantity(baseUnitsQuantity);
            batch.setQuantityRemaining(baseUnitsQuantity);
            batch.setBuyPrice(item.getBuyPrice().divide(BigDecimal.valueOf(conversionFactor), 4, RoundingMode.HALF_UP));
            batch.setPurchaseDate(purchase.getDate());
            batch.setExpiryDate(item.getExpiryDate());
            productBatchRepository.save(batch);

            // Update product stock
            Product product = productRepository.findById(item.getProduct().getId()).orElseThrow();
            product.setStock(product.getStock() + baseUnitsQuantity);
            productRepository.save(product);

            InventoryMovement movement = new InventoryMovement();
            movement.setProduct(product);
            movement.setBatch(batch);
            movement.setMovementType(MovementType.PURCHASE);
            movement.setQuantityChange(baseUnitsQuantity);
            movement.setUnitCost(batch.getBuyPrice());
            movement.setReferenceType("PURCHASE_ITEM");
            movement.setReferenceId(item.getId());
            movement.setUser(purchase.getUser());
            inventoryMovementRepository.save(movement);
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
        if (item.getBuyPrice().signum() <= 0)
            throw new ValidationException("Buy price cannot be negative");
        if (item.getTax().signum() < 0)
            throw new ValidationException("Tax cannot be negative");
    }
}
