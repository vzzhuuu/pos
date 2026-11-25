package com.vince.pos.purchasing;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.catalog.ProductUnit;
import com.vince.pos.catalog.ProductUnitRepository;
import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.inventory.*;
import com.vince.pos.sales.PendingCostService;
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
    private final AuditService auditService;
    private final CurrentUserService currentUserService;
    private final PendingCostService pendingCostService;

    public PurchaseService(PurchaseRepository purchaseRepository, PurchaseItemRepository purchaseItemRepository,
                           ProductBatchRepository productBatchRepository, ProductRepository productRepository,
                           ProductUnitRepository productUnitRepository,
                           InventoryMovementRepository inventoryMovementRepository,
                           AuditService auditService, CurrentUserService currentUserService,
                           PendingCostService pendingCostService) {
        this.purchaseRepository = purchaseRepository;
        this.purchaseItemRepository = purchaseItemRepository;
        this.productBatchRepository = productBatchRepository;
        this.productRepository = productRepository;
        this.productUnitRepository = productUnitRepository;
        this.inventoryMovementRepository = inventoryMovementRepository;
        this.auditService = auditService;
        this.currentUserService = currentUserService;
        this.pendingCostService = pendingCostService;
    }

    public List<Purchase> getAll() {
        return purchaseRepository.findAll();
    }

    public Purchase getById(Long id) {
        return purchaseRepository.findById(id).orElseThrow();
    }

    // The only way a purchase is recorded. Past purchases are never edited or deleted.
    @Transactional
    public Purchase createWithItems(PurchaseRequestDTO request) {
        Purchase header = request.getPurchase();
        if (header == null)
            throw new ValidationException("Purchase details are required");
        if (request.getItems() == null || request.getItems().isEmpty())
            throw new ValidationException("A purchase needs at least one item");
        for (PurchaseItem item : request.getItems()) {
            validatePurchaseItemData(item);
        }

        // The browser never decides who made the purchase, or which existing rows get overwritten
        header.setId(null);
        header.setUser(currentUserService.require());
        Purchase purchase = purchaseRepository.save(header);

        for (PurchaseItem item : request.getItems()) {
            item.setId(null);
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
            // Sales made before this purchase was entered take their cost from this batch
            pendingCostService.settle(product, batch, purchase.getUser());
        }

        auditService.record(AuditAction.PURCHASE_CREATED, "Purchase", purchase.getId(), null,
                (purchase.getSupplier() == null ? "no supplier" : "supplier " + purchase.getSupplier().getId())
                        + ", " + request.getItems().size() + " item(s), total " + purchase.getTotalAmount());
        return purchase;
    }

    public void validatePurchaseItemData(PurchaseItem item) {
        if (item.getQuantity() <= 0)
            throw new ValidationException("Quantity must be greater than 0");
        if (item.getBuyPrice() == null || item.getBuyPrice().signum() <= 0)
            throw new ValidationException("Buy price must be greater than 0");
        if (item.getTax() != null && item.getTax().signum() < 0)
            throw new ValidationException("Tax cannot be negative");
        if (item.getProduct() == null || item.getProduct().getId() == null)
            throw new ValidationException("Each item needs a product");
    }
}