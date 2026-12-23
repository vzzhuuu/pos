package com.vince.pos.purchasing;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.catalog.ProductUnit;
import com.vince.pos.catalog.ProductUnitRepository;
import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.identity.User;
import com.vince.pos.inventory.*;
import com.vince.pos.partners.Supplier;
import com.vince.pos.partners.SupplierRepository;
import com.vince.pos.payments.PaymentTerm;
import com.vince.pos.salesrules.PendingCostService;
import com.vince.pos.salesrules.SaleCostCorrectionService;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.IdempotencyKeys;
import com.vince.pos.shared.ListPaging;
import com.vince.pos.shared.PageResponse;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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
    private final SupplierRepository supplierRepository;
    private final SaleCostCorrectionService saleCostCorrectionService;
    private final ApplicationEventPublisher events;

    // How far back a purchase may be dated (a delivery entered late). Change with pos.purchases.max-backdate-days
    @Value("${pos.purchases.max-backdate-days:30}")
    private int maxBackdateDays = 30;

    public PurchaseService(PurchaseRepository purchaseRepository, PurchaseItemRepository purchaseItemRepository,
                           ProductBatchRepository productBatchRepository, ProductRepository productRepository,
                           ProductUnitRepository productUnitRepository,
                           InventoryMovementRepository inventoryMovementRepository,
                           AuditService auditService, CurrentUserService currentUserService,
                           PendingCostService pendingCostService, SupplierRepository supplierRepository,
                           SaleCostCorrectionService saleCostCorrectionService, ApplicationEventPublisher events) {
        this.purchaseRepository = purchaseRepository;
        this.purchaseItemRepository = purchaseItemRepository;
        this.productBatchRepository = productBatchRepository;
        this.productRepository = productRepository;
        this.productUnitRepository = productUnitRepository;
        this.inventoryMovementRepository = inventoryMovementRepository;
        this.auditService = auditService;
        this.currentUserService = currentUserService;
        this.pendingCostService = pendingCostService;
        this.supplierRepository = supplierRepository;
        this.saleCostCorrectionService = saleCostCorrectionService;
        this.events = events;
    }

    public PageResponse<Purchase> search(String month, String text, int page, int size) {
        ListPaging.MonthRange range = ListPaging.month(month);
        return PageResponse.of(purchaseRepository.search(range.unbounded(), range.from(), range.to(),
                ListPaging.text(text), ListPaging.page(page, size)));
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

        String key = IdempotencyKeys.clean(header.getIdempotencyKey());
        header.setIdempotencyKey(key);
        if (key != null) {
            Optional<Purchase> already = purchaseRepository.findByIdempotencyKey(key);
            if (already.isPresent()) return already.get();
        }

        header.setSupplierInvoiceNumber(checkedInvoiceNumber(header));

        if (request.getItems() == null || request.getItems().isEmpty())
            throw new ValidationException("A purchase needs at least one item");
        for (PurchaseItem item : request.getItems()) {
            priceLine(item);                      // the server works out price and subtotal itself
            validatePurchaseItemData(item);
        }
        header.setDate(checkedPurchaseDate(header.getDate()));
        header.setTotalAmount(request.getItems().stream()
                .map(PurchaseItem::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add));

        if (header.getPaymentTerm() == null) {
            header.setPaymentTerm(PaymentTerm.COD);   // no term sent means paid at delivery
        }
        if (header.getPaymentTerm() != PaymentTerm.COD && header.getSupplier() == null) {
            throw new ValidationException("Pick a supplier for a purchase that is paid later");
        }

        // The browser never decides who made the purchase, or which existing rows get overwritten
        header.setId(null);
        header.setUser(currentUserService.require());
        header.setStatus(DocumentStatus.POSTED);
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
        events.publishEvent(new PurchasePosted(purchase.getId(),
                purchase.getSupplier() == null ? null : purchase.getSupplier().getId(),
                purchase.getTotalAmount(), purchase.getPaymentTerm(), purchase.getDate()));
        return purchase;
    }

    // Same maths as the purchases screen: discount off the base price, then quantity x price + tax
    private void priceLine(PurchaseItem item) {
        BigDecimal base = item.getBasePrice();
        BigDecimal discount = item.getSupplierDiscount() == null ? BigDecimal.ZERO : item.getSupplierDiscount();
        if (discount.signum() < 0)
            throw new ValidationException("Discount cannot be negative");
        if (base != null && base.signum() > 0) {
            BigDecimal discountAmount = "percent".equals(item.getDiscountType())
                    ? base.multiply(discount).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP)
                    : discount;
            item.setBuyPrice(base.subtract(discountAmount).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP));
        } else if (item.getBuyPrice() != null) {
            item.setBasePrice(item.getBuyPrice());   // no breakdown sent: the price is final
            discount = BigDecimal.ZERO;
        }
        item.setSupplierDiscount(discount);
        BigDecimal tax = item.getTax() == null ? BigDecimal.ZERO : item.getTax();
        item.setTax(tax);
        if (item.getBuyPrice() != null) {
            item.setSubtotal(item.getBuyPrice().multiply(BigDecimal.valueOf(item.getQuantity()))
                    .add(tax).setScale(2, RoundingMode.HALF_UP));
        }
    }

    // No date means now. Backdating is allowed (late entry) up to maxBackdateDays; the future never is.
    private LocalDateTime checkedPurchaseDate(LocalDateTime date) {
        LocalDateTime now = LocalDateTime.now();
        if (date == null) return now;
        checkNotInFuture(date);
        if (date.toLocalDate().isBefore(now.toLocalDate().minusDays(maxBackdateDays)))
            throw new ValidationException("A purchase can't be dated more than " + maxBackdateDays + " days ago");
        return date;
    }

    // The same supplier invoice entered twice is almost always one delivery recorded twice
    private String checkedInvoiceNumber(Purchase header) {
        String number = header.getSupplierInvoiceNumber() == null ? null : header.getSupplierInvoiceNumber().trim();
        if (number == null || number.isEmpty()) return null;
        if (number.length() > 50)
            throw new ValidationException("The supplier invoice number is too long (maximum 50 characters)");
        if (header.getSupplier() == null || header.getSupplier().getId() == null)
            throw new ValidationException("Pick a supplier to record the supplier's invoice number");
        if (purchaseRepository.existsBySupplierIdAndSupplierInvoiceNumberIgnoreCaseAndStatusNot(
                header.getSupplier().getId(), number, DocumentStatus.REVERSED))
            throw new ValidationException("This supplier already has a purchase with invoice number " + number);
        return number;
    }

    private void checkNotInFuture(LocalDateTime date) {
        if (date.toLocalDate().isAfter(LocalDate.now()))
            throw new ValidationException("A purchase can't be dated in the future");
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

    // Takes a whole purchase back out. Only possible while none of its stock has been used:
    // history is never rewritten, so anything already sold or adjusted needs a stock adjustment instead.
    @Transactional
    public Purchase reversePurchase(Long purchaseId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new ValidationException("A reason is required to reverse a purchase");
        }
        Purchase purchase = getById(purchaseId);
        if (purchase.getStatus() != DocumentStatus.POSTED) {
            throw new ValidationException("Only a posted purchase can be reversed");
        }

        // Check everything first, so a refusal changes nothing
        List<ProductBatch> batches = new ArrayList<>();
        for (PurchaseItem item : purchaseItemRepository.findByPurchaseId(purchaseId)) {
            batches.addAll(productBatchRepository.findByPurchaseItemId(item.getId()));
        }
        for (ProductBatch batch : batches) {
            if (batch.getQuantityRemaining() != batch.getQuantity()) {
                throw new ValidationException("This purchase can't be reversed: stock from it has already been used ("
                        + batch.getProduct().getName() + ": " + batch.getQuantityRemaining() + " of "
                        + batch.getQuantity() + " left). Use a stock adjustment for what is still on the shelf.");
            }
        }

        User user = currentUserService.require();
        for (ProductBatch batch : batches) {
            Product product = productRepository.findById(batch.getProduct().getId()).orElseThrow();
            product.setStock(product.getStock() - batch.getQuantity());
            productRepository.save(product);

            batch.setQuantityRemaining(0);            // the batch keeps its original quantity as the record
            productBatchRepository.save(batch);

            InventoryMovement movement = new InventoryMovement();
            movement.setProduct(product);
            movement.setBatch(batch);
            movement.setMovementType(MovementType.PURCHASE_REVERSAL);
            movement.setQuantityChange(-batch.getQuantity());
            movement.setUnitCost(batch.getBuyPrice());
            movement.setReferenceType("PURCHASE_ITEM");
            movement.setReferenceId(batch.getPurchaseItem().getId());
            movement.setUser(user);
            movement.setNote("Purchase reversed");
            inventoryMovementRepository.save(movement);
        }

        purchase.setStatus(DocumentStatus.REVERSED);
        purchaseRepository.save(purchase);
        auditService.record(AuditAction.PURCHASE_REVERSED, "Purchase", purchaseId, reason,
                "Purchase " + purchaseId + " reversed, " + batches.size() + " batch(es), total "
                        + purchase.getTotalAmount());
        events.publishEvent(new PurchaseReversed(purchaseId));
        return purchase;
    }

    // Fixes who the purchase was from and when. Quantities and costs are not touched.
    // The purchase's batches follow, so FEFO ties, price history and reports stay consistent.
    @Transactional
    public Purchase editHeader(Long purchaseId, PurchaseHeaderEditDTO request) {
        if (request.getReason() == null || request.getReason().isBlank()) {
            throw new ValidationException("A reason is required to edit a purchase");
        }
        if (request.getSupplierId() == null && request.getDate() == null) {
            throw new ValidationException("Nothing to change: send a supplier, a date, or both");
        }
        Purchase purchase = getById(purchaseId);
        if (purchase.getStatus() != DocumentStatus.POSTED) {
            throw new ValidationException("Only a posted purchase can be edited");
        }

        Supplier newSupplier = null;
        if (request.getSupplierId() != null) {
            newSupplier = supplierRepository.findById(request.getSupplierId())
                    .orElseThrow(() -> new ValidationException("Supplier not found"));
        }

        // Sending the supplier it already has is not a change
        boolean supplierChanged = newSupplier != null
                && (purchase.getSupplier() == null || !purchase.getSupplier().getId().equals(newSupplier.getId()));

        String invoice = purchase.getSupplierInvoiceNumber();
        if (supplierChanged && invoice != null
                && purchaseRepository.existsBySupplierIdAndSupplierInvoiceNumberIgnoreCaseAndStatusNot(
                newSupplier.getId(), invoice, DocumentStatus.REVERSED)) {
            throw new ValidationException("The new supplier already has a purchase with invoice number " + invoice);
        }

        String before = nameOf(purchase.getSupplier()) + ", " + purchase.getDate();
        if (newSupplier != null) {
            purchase.setSupplier(newSupplier);
        }
        if (request.getDate() != null) {
            checkNotInFuture(request.getDate());
            purchase.setDate(request.getDate());
        }
        purchaseRepository.save(purchase);

        if (supplierChanged) {
            events.publishEvent(new PurchaseSupplierChanged(purchaseId, newSupplier.getId()));
        }

        for (PurchaseItem item : purchaseItemRepository.findByPurchaseId(purchaseId)) {
            for (ProductBatch batch : productBatchRepository.findByPurchaseItemId(item.getId())) {
                if (newSupplier != null) {
                    batch.setSupplier(newSupplier);
                }
                if (request.getDate() != null) {
                    batch.setPurchaseDate(request.getDate());
                }
                productBatchRepository.save(batch);
            }
        }

        auditService.record(AuditAction.PURCHASE_EDITED, "Purchase", purchaseId, request.getReason(),
                "Purchase " + purchaseId + " changed from [" + before + "] to ["
                        + nameOf(purchase.getSupplier()) + ", " + purchase.getDate() + "]");
        return purchase;
    }

    // Fixes the expiry date of one purchase line, and of the batch(es) made from it.
    @Transactional
    public Purchase correctExpiry(Long purchaseId, Long itemId, LocalDateTime newExpiry, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new ValidationException("A reason is required to correct an expiry date");
        }
        if (newExpiry == null) {
            throw new ValidationException("An expiry date is required");
        }
        Purchase purchase = getById(purchaseId);
        if (purchase.getStatus() != DocumentStatus.POSTED) {
            throw new ValidationException("Only a posted purchase can be edited");
        }
        PurchaseItem item = purchaseItemRepository.findById(itemId)
                .orElseThrow(() -> new ValidationException("Purchase line not found"));
        if (item.getPurchase() == null || !purchaseId.equals(item.getPurchase().getId())) {
            throw new ValidationException("That line does not belong to this purchase");
        }

        LocalDateTime before = item.getExpiryDate();
        item.setExpiryDate(newExpiry);
        purchaseItemRepository.save(item);
        for (ProductBatch batch : productBatchRepository.findByPurchaseItemId(itemId)) {
            batch.setExpiryDate(newExpiry);
            productBatchRepository.save(batch);
        }

        auditService.record(AuditAction.PURCHASE_EXPIRY_CORRECTED, "Purchase", purchaseId, reason,
                item.getProduct().getName() + " expiry changed from " + before + " to " + newExpiry);
        return purchase;
    }

    // Fixes the buy price of one purchase line. The batch, the units already sold from it and the
    // sale line costs all follow, so profit reports become right. Ledger history is not rewritten:
    // a COST_CORRECTION row records the change instead.
    @Transactional
    public Purchase correctCost(Long purchaseId, Long itemId, BigDecimal newBuyPrice, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new ValidationException("A reason is required to correct a cost");
        }
        if (newBuyPrice == null || newBuyPrice.signum() <= 0) {
            throw new ValidationException("Buy price must be greater than 0");
        }
        Purchase purchase = getById(purchaseId);
        if (purchase.getStatus() != DocumentStatus.POSTED) {
            throw new ValidationException("Only a posted purchase can be corrected");
        }
        PurchaseItem item = purchaseItemRepository.findById(itemId)
                .orElseThrow(() -> new ValidationException("Purchase line not found"));
        if (item.getPurchase() == null || !purchaseId.equals(item.getPurchase().getId())) {
            throw new ValidationException("That line does not belong to this purchase");
        }
        BigDecimal oldBuyPrice = item.getBuyPrice();
        if (newBuyPrice.compareTo(oldBuyPrice) == 0) {
            throw new ValidationException("The cost is unchanged");
        }
        List<ProductBatch> batches = productBatchRepository.findByPurchaseItemId(itemId);
        if (batches.isEmpty()) {
            throw new ValidationException("This purchase line has no stock batch to correct");
        }

        User user = currentUserService.require();
        int unitsRestated = 0;
        BigDecimal salesCostChange = BigDecimal.ZERO;
        for (ProductBatch batch : batches) {
            // Work the factor out from what was actually received: the unit's factor may have changed since
            int factor = batch.getQuantity() / item.getQuantity();
            BigDecimal oldCost = batch.getBuyPrice();
            BigDecimal newCost = newBuyPrice.divide(BigDecimal.valueOf(factor), 4, RoundingMode.HALF_UP);
            BigDecimal change = newCost.subtract(oldCost);

            int units = saleCostCorrectionService.applyCostChange(batch, change);
            unitsRestated += units;
            salesCostChange = salesCostChange.add(change.multiply(BigDecimal.valueOf(units)));

            batch.setBuyPrice(newCost);
            productBatchRepository.save(batch);

            InventoryMovement note = new InventoryMovement();
            note.setProduct(batch.getProduct());
            note.setBatch(batch);
            note.setMovementType(MovementType.COST_CORRECTION);
            note.setQuantityChange(0);
            note.setUnitCost(newCost);
            note.setReferenceType("PURCHASE_ITEM");
            note.setReferenceId(item.getId());
            note.setUser(user);
            note.setNote("Cost corrected from " + oldCost + " to " + newCost + " per unit");
            inventoryMovementRepository.save(note);
        }

        BigDecimal oldSubtotal = item.getSubtotal() == null ? BigDecimal.ZERO : item.getSubtotal();
        BigDecimal tax = item.getTax() == null ? BigDecimal.ZERO : item.getTax();
        item.setBuyPrice(newBuyPrice);
        item.setSubtotal(newBuyPrice.multiply(BigDecimal.valueOf(item.getQuantity()))
                .add(tax).setScale(2, RoundingMode.HALF_UP));
        purchaseItemRepository.save(item);

        // The purchase total moves by exactly what this line changed
        BigDecimal oldTotal = purchase.getTotalAmount() == null ? BigDecimal.ZERO : purchase.getTotalAmount();
        purchase.setTotalAmount(oldTotal.add(item.getSubtotal().subtract(oldSubtotal)));
        purchaseRepository.save(purchase);
        events.publishEvent(new PurchaseTotalChanged(purchaseId, purchase.getTotalAmount()));

        auditService.record(AuditAction.PURCHASE_COST_CORRECTED, "Purchase", purchaseId, reason,
                item.getProduct().getName() + ": buy price " + oldBuyPrice + " -> " + newBuyPrice
                        + ", " + unitsRestated + " sold unit(s) restated, cost of sales changed by " + salesCostChange);
        return purchase;
    }

    private String nameOf(Supplier supplier) {
        return supplier == null ? "none" : supplier.getName();
    }
}