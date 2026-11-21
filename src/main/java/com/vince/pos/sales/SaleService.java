package com.vince.pos.sales;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.catalog.ProductUnit;
import com.vince.pos.catalog.ProductUnitRepository;
import com.vince.pos.inventory.*;
import com.vince.pos.shared.DocumentNumberService;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.exception.ValidationException;
import com.vince.pos.shared.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;
import java.util.Optional;

@Service
public class SaleService {

    private final SaleRepository saleRepository;
    private final SaleItemRepository saleItemRepository;
    private final SaleAdjustmentRepository saleAdjustmentRepository;
    private final ProductRepository productRepository;
    private final ProductBatchRepository productBatchRepository;
    private final ProductUnitRepository productUnitRepository;
    private final DebtRepository debtRepository;
    private final SaleItemAllocationRepository saleItemAllocationRepository;
    private final InventoryMovementRepository inventoryMovementRepository;
    private final AuditService auditService;
    private final DocumentNumberService documentNumberService;

    public SaleService(SaleRepository saleRepository,
                       SaleItemRepository saleItemRepository,
                       SaleAdjustmentRepository saleAdjustmentRepository,
                       ProductRepository productRepository,
                       ProductBatchRepository productBatchRepository,
                       ProductUnitRepository productUnitRepository,
                       DebtRepository debtRepository,
                       SaleItemAllocationRepository saleItemAllocationRepository,
                       InventoryMovementRepository inventoryMovementRepository,
                       AuditService auditService,
                       DocumentNumberService documentNumberService) {
        this.saleRepository = saleRepository;
        this.saleItemRepository = saleItemRepository;
        this.saleAdjustmentRepository = saleAdjustmentRepository;
        this.productRepository = productRepository;
        this.productBatchRepository = productBatchRepository;
        this.productUnitRepository = productUnitRepository;
        this.debtRepository = debtRepository;
        this.saleItemAllocationRepository = saleItemAllocationRepository;
        this.inventoryMovementRepository = inventoryMovementRepository;
        this.auditService = auditService;
        this.documentNumberService = documentNumberService;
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

    // Loads the full unit (the JSON only carries its id) and returns how many base units one sold unit is.
    private int resolveConversionFactor(SaleItem item) {
        if (item.getProductUnit() == null || item.getProductUnit().getId() == null) return 1;
        ProductUnit fullUnit = productUnitRepository.findById(item.getProductUnit().getId()).orElseThrow();
        item.setProductUnit(fullUnit);
        return fullUnit.getConversionFactor();
    }

    // Takes `quantity` base units for a sale line from sellable batches, earliest expiry first (FEFO).
    // Writes one allocation (batch, quantity, cost) and one ledger movement per batch used.
    // Blocks the sale if there isn't enough unexpired stock. The item must already be saved.
    private void allocateStock(SaleItem item, int quantity) {
        Product product = productRepository.findById(item.getProduct().getId()).orElseThrow();
        List<ProductBatch> batches = productBatchRepository
                .findSellableBatchesFefo(product.getId(), LocalDateTime.now());

        int available = batches.stream().mapToInt(ProductBatch::getQuantityRemaining).sum();
        if (available < quantity) {
            throw new ValidationException("Not enough stock for " + product.getName()
                    + ": need " + quantity + ", only " + available + " available (expired stock excluded)");
        }

        int remaining = quantity;
        for (ProductBatch batch : batches) {
            if (remaining <= 0) break;

            int take = Math.min(remaining, batch.getQuantityRemaining());
            batch.setQuantityRemaining(batch.getQuantityRemaining() - take);
            productBatchRepository.save(batch);

            saleItemAllocationRepository.save(
                    new SaleItemAllocation(null, item, batch, take, batch.getBuyPrice()));
            item.setCost(item.getCost().add(batch.getBuyPrice().multiply(BigDecimal.valueOf(take))));
            recordMovement(product, batch, item, MovementType.SALE, -take);

            // Keep the older single-batch field pointing at the first batch used (returns still read it until Step C).
            if (item.getBatch() == null) item.setBatch(batch);
            remaining -= take;
        }

        product.setStock(product.getStock() - quantity);
        productRepository.save(product);
    }

    private void recordMovement(Product product, ProductBatch batch, SaleItem item,
                                MovementType type, int quantityChange) {
        InventoryMovement movement = new InventoryMovement();
        movement.setProduct(product);
        movement.setBatch(batch);
        movement.setMovementType(type);
        movement.setQuantityChange(quantityChange);
        movement.setUnitCost(batch.getBuyPrice());
        movement.setReferenceType("SALE_ITEM");
        movement.setReferenceId(item.getId());
        movement.setUser(item.getSale().getUser());
        inventoryMovementRepository.save(movement);
    }

    @Transactional
    public Sale createWithItems(SaleRequestDTO request) {
        validateSale(request.getSale());
        for (SaleItem item : request.getItems()) {
            validateSaleItemData(item);
        }

        // Number and status are decided by the server, never by the browser
        Sale newSale = request.getSale();
        newSale.setSaleCode(documentNumberService.nextSaleCode(LocalDateTime.now()));
        newSale.setStatus(DocumentStatus.POSTED);
        newSale.setReversalOfId(null);

        Sale sale = saleRepository.save(request.getSale());

        for (SaleItem item : request.getItems()) {
            item.setSale(sale);
            item.setCost(BigDecimal.ZERO);   // never trust a cost sent from the browser

            int baseUnitsToDeduct = item.getQuantity() * resolveConversionFactor(item);

            saleItemRepository.save(item);            // save first: allocations need the item's id
            allocateStock(item, baseUnitsToDeduct);
            saleItemRepository.save(item);            // saves the first-batch reference set above
        }

        // auto create debt if not settled
        if (sale.getPaymentStatus() != PaymentStatus.SETTLED && sale.getCustomer() != null) {
            LocalDateTime dueDate = calculateDueDate(sale.getPaymentTerm());
            Debt debt = new Debt();
            debt.setSale(sale);
            debt.setCustomer(sale.getCustomer());
            debt.setAmountOwed(sale.getFinalAmount());
            debt.setAmountPaid(BigDecimal.ZERO);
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

    @Transactional
    public Sale processReturn(ReturnRequestDTO request) {
        SaleItem item = saleItemRepository.findById(request.getSaleItemId()).orElseThrow();

        if (request.getReturnQuantity() <= 0) {
            throw new ValidationException("Return quantity must be greater than 0");
        }
        if (request.getReturnQuantity() > item.getQuantity()) {
            throw new ValidationException("Cannot return more than was sold");
        }

        requirePosted(item.getSale());

        int factor = item.getProductUnit() != null ? item.getProductUnit().getConversionFactor() : 1;
        int returnedBaseUnits = request.getReturnQuantity() * factor;

        int restocked = restoreFromAllocations(item, returnedBaseUnits, MovementType.RETURN, true);

        String restockNote;
        if (restocked == returnedBaseUnits) {
            restockNote = "Restocked " + restocked + " units";
        } else if (restocked == 0) {
            restockNote = "Not restocked (expired batch or no batch record) - refund only";
        } else {
            restockNote = "Restocked " + restocked + " of " + returnedBaseUnits
                    + " units (the rest came from expired batches) - refund only for those";
        }

        // Reduce the sale item quantity and subtotal
        BigDecimal unitPrice = item.getUnitPrice();
        item.setQuantity(item.getQuantity() - request.getReturnQuantity());
        item.setSubtotal(Money.round(unitPrice.multiply(BigDecimal.valueOf(item.getQuantity())).subtract(item.getDiscount())));
        saleItemRepository.save(item);

        // Recalculate sale totals
        Sale sale = item.getSale();
        List<SaleItem> allItems = saleItemRepository.findBySaleId(sale.getId());
        BigDecimal newTotal = allItems.stream().map(SaleItem::getSubtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        sale.setTotal(newTotal);
        sale.setFinalAmount(Money.round(newTotal.subtract(sale.getDiscount()).add(sale.getTax())));
        sale.setModified(true);
        saleRepository.save(sale);

        // Log the adjustment
        SaleAdjustment adjustment = new SaleAdjustment();
        adjustment.setSale(sale);
        adjustment.setUser(sale.getUser());
        adjustment.setReason("Return: " + request.getReturnQuantity() + "x " + item.getProduct().getName()
                + " - " + restockNote + " - " + request.getReason());
        saleAdjustmentRepository.save(adjustment);
        auditService.record(AuditAction.SALE_RETURNED, "Sale", sale.getId(), request.getReason(),
                request.getReturnQuantity() + "x " + item.getProduct().getName() + " - " + restockNote);

        return sale;
    }

    public Map<String, Object> getReturnInfo(long saleId) {
        Sale sale = getById(saleId);
        List<SaleItem> items = saleItemRepository.findBySaleId(saleId);

        List<Map<String, Object>> itemInfos = items.stream().map(item -> {
            Map<String, Object> info = new HashMap<>();
            info.put("saleItemId", item.getId());
            info.put("productName", item.getProduct().getName());
            info.put("quantitySold", item.getQuantity());
            info.put("unitPrice", item.getUnitPrice());

            ProductBatch batch = item.getBatch();
            if (batch != null) {
                boolean isExpired = batch.getExpiryDate() != null && batch.getExpiryDate().isBefore(LocalDateTime.now());
                info.put("batchExpiryDate", batch.getExpiryDate());
                info.put("saleDate", sale.getDate());
                info.put("wouldRestock", !isExpired);
                info.put("expiredAtTimeOfSale", batch.getExpiryDate() != null && batch.getExpiryDate().isBefore(sale.getDate()));
            } else {
                info.put("wouldRestock", false);
                info.put("batchExpiryDate", null);
            }

            List<Map<String, Object>> allocationInfos = saleItemAllocationRepository
                    .findBySaleItemId(item.getId()).stream().map(a -> {
                        Map<String, Object> ai = new HashMap<>();
                        ai.put("batchId", a.getBatch().getId());
                        ai.put("quantity", a.getQuantity());
                        ai.put("batchExpiryDate", a.getBatch().getExpiryDate());
                        ai.put("expired", a.getBatch().getExpiryDate() != null
                                && a.getBatch().getExpiryDate().isBefore(LocalDateTime.now()));
                        return ai;
                    }).toList();
            info.put("allocations", allocationInfos);

            return info;
        }).toList();

        Map<String, Object> result = new HashMap<>();
        result.put("saleCode", sale.getSaleCode());
        result.put("saleDate", sale.getDate());
        result.put("customer", sale.getCustomer() != null ? sale.getCustomer().getName() : "Walk-in");
        result.put("items", itemInfos);

        return result;
    }

    @Transactional
    public Sale editSale(EditSaleRequestDTO request) {
        validateSale(request.getUpdatedSale());
        for (SaleItem item : request.getUpdatedItems()) {
            validateSaleItemData(item);
        }
        for (SaleItem item : request.getNewItems()) {
            validateSaleItemData(item);
        }

        Sale sale = getById(request.getSaleId());
        requirePosted(sale);

        // Handle removed items - restore full quantity to their batch
        for (Long itemId : request.getRemovedItemIds()) {
            SaleItem item = saleItemRepository.findById(itemId).orElseThrow();
            int factor = item.getProductUnit() != null ? item.getProductUnit().getConversionFactor() : 1;
            restoreFromAllocations(item, item.getQuantity() * factor, MovementType.SALE_EDIT, false);
            saleItemRepository.delete(item);
        }

        // Handle updated items
        for (SaleItem updatedItem : request.getUpdatedItems()) {
            SaleItem existing = saleItemRepository.findById(updatedItem.getId()).orElseThrow();
            int oldQty = existing.getQuantity();
            int newQty = updatedItem.getQuantity();
            int delta = newQty - oldQty;

            int factor = existing.getProductUnit() != null ? existing.getProductUnit().getConversionFactor() : 1;

            if (delta > 0) {
                // Quantity increased: take the extra from stock, in base units
                allocateStock(existing, delta * factor);
            } else if (delta < 0) {
                restoreFromAllocations(existing, -delta * factor, MovementType.SALE_EDIT, false);
            }

            existing.setQuantity(newQty);
            existing.setUnitPrice(updatedItem.getUnitPrice());
            existing.setDiscount(updatedItem.getDiscount());
            existing.setSubtotal(Money.round(updatedItem.getUnitPrice()
                    .multiply(BigDecimal.valueOf(newQty))
                    .subtract(updatedItem.getDiscount())));
            saleItemRepository.save(existing);
        }

        for (SaleItem newItem : request.getNewItems()) {
            newItem.setSale(sale);
            newItem.setCost(BigDecimal.ZERO);   // never trust a cost sent from the browser
            int baseUnits = newItem.getQuantity() * resolveConversionFactor(newItem);
            saleItemRepository.save(newItem);
            allocateStock(newItem, baseUnits);
            saleItemRepository.save(newItem);
        }

        // Update sale fields from updatedSale
        sale.setDiscount(request.getUpdatedSale().getDiscount());
        sale.setTax(request.getUpdatedSale().getTax());
        sale.setPaymentStatus(request.getUpdatedSale().getPaymentStatus());
        sale.setPaymentTerm(request.getUpdatedSale().getPaymentTerm());

        // Recalculate totals from final item list
        List<SaleItem> finalItems = saleItemRepository.findBySaleId(sale.getId());
        BigDecimal newTotal = finalItems.stream().map(SaleItem::getSubtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        sale.setTotal(newTotal);
        sale.setFinalAmount(Money.round(newTotal.subtract(sale.getDiscount()).add(sale.getTax())));
        sale.setModified(true);
        saleRepository.save(sale);

        // Log the adjustment
        SaleAdjustment adjustment = new SaleAdjustment();
        adjustment.setSale(sale);
        adjustment.setUser(sale.getUser());
        adjustment.setReason("Sale manually edited by staff");
        saleAdjustmentRepository.save(adjustment);
        auditService.record(AuditAction.SALE_EDITED, "Sale", sale.getId(), null,
                "removed " + request.getRemovedItemIds().size()
                        + ", changed " + request.getUpdatedItems().size()
                        + ", added " + request.getNewItems().size() + " lines");

        return sale;
    }

    // Puts `baseUnits` of a sale line back into the batches it came from, last-allocated first.
// skipExpired = true is for customer returns: goods from an expired batch are refunded but not restocked.
// Edits and removed lines pass false, because the goods never really left.
// Allocations shrink by what was put back, so cost reports stay correct.
// Returns how many base units were actually restocked.
    private int restoreFromAllocations(SaleItem item, int baseUnits, MovementType type, boolean skipExpired) {
        Product product = productRepository.findById(item.getProduct().getId()).orElseThrow();
        List<SaleItemAllocation> allocations =
                saleItemAllocationRepository.findBySaleItemIdOrderByIdDesc(item.getId());
        LocalDateTime now = LocalDateTime.now();

        int remaining = baseUnits;
        int restocked = 0;

        for (SaleItemAllocation allocation : allocations) {
            if (remaining <= 0) break;

            int portion = Math.min(remaining, allocation.getQuantity());
            ProductBatch batch = allocation.getBatch();
            boolean expired = batch.getExpiryDate() != null && batch.getExpiryDate().isBefore(now);

            if (!(skipExpired && expired)) {
                batch.setQuantityRemaining(batch.getQuantityRemaining() + portion);
                productBatchRepository.save(batch);
                recordMovement(product, batch, item, type, portion);
                restocked += portion;
                // cost leaves the line only when stock really goes back; refunded expired goods stay a loss
                item.setCost(item.getCost().subtract(allocation.getUnitCost().multiply(BigDecimal.valueOf(portion))));
            }

            allocation.setQuantity(allocation.getQuantity() - portion);
            if (allocation.getQuantity() == 0) {
                saleItemAllocationRepository.delete(allocation);
            } else {
                saleItemAllocationRepository.save(allocation);
            }
            remaining -= portion;
        }

        product.setStock(product.getStock() + restocked);
        productRepository.save(product);
        return restocked;
    }

    private void validateSale(Sale sale) {
        if (sale.getDiscount().signum() < 0)
            throw new ValidationException("Sale discount cannot be negative");
        if (sale.getTax().signum() < 0)
            throw new ValidationException("Tax cannot be negative");
        if (sale.getDiscount().compareTo(sale.getTotal()) > 0)
            throw new ValidationException("Total discount cannot exceed sale subtotal");
    }

    private void validateSaleItemData(SaleItem item) {
        if (item.getQuantity() < 0)
            throw new ValidationException("Quantity must be greater than 0");
        if (item.getUnitPrice().signum() < 0)
            throw new ValidationException("Unit price cannot be negative");
        if (item.getDiscount().signum() < 0)
            throw new ValidationException("Discount cannot be negative");

        BigDecimal itemTotal = item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
        if (item.getDiscount().compareTo(itemTotal) > 0)
            throw new ValidationException("Discount cannot exceed item price for " +
                    (item.getProduct() != null ? item.getProduct().getName() : "item"));
    }

    @Transactional
    public Map<String, Object> reverseSale(Long saleId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new ValidationException("A reason is required to reverse a sale");
        }
        Sale sale = getById(saleId);
        if (sale.getStatus() != DocumentStatus.POSTED) {
            throw new ValidationException("Only a posted sale can be reversed");
        }

        // The sale never happened: everything goes back on the shelf, expired or not
        for (SaleItem item : saleItemRepository.findBySaleId(saleId)) {
            int factor = item.getProductUnit() != null ? item.getProductUnit().getConversionFactor() : 1;
            restoreFromAllocations(item, item.getQuantity() * factor, MovementType.SALE_REVERSAL, false);
            saleItemRepository.save(item);
        }

        // Money the shop now owes back to the customer
        BigDecimal refundDue = BigDecimal.ZERO;
        if (sale.getPaymentStatus() == PaymentStatus.SETTLED) {
            refundDue = sale.getFinalAmount();
        }
        Optional<Debt> debt = debtRepository.findBySaleId(saleId);
        if (debt.isPresent()) {
            Debt d = debt.get();
            refundDue = d.getAmountPaid();            // only what they already paid
            d.setAmountOwed(d.getAmountPaid());       // nothing outstanding any more
            d.setPaymentStatus(PaymentStatus.SETTLED);
            debtRepository.save(d);
        }

        sale.setStatus(DocumentStatus.REVERSED);
        saleRepository.save(sale);

        SaleAdjustment adjustment = new SaleAdjustment();
        adjustment.setSale(sale);
        adjustment.setUser(sale.getUser());
        adjustment.setReason("Sale reversed - " + reason);
        saleAdjustmentRepository.save(adjustment);

        auditService.record(AuditAction.SALE_REVERSED, "Sale", saleId, reason,
                "Sale " + sale.getSaleCode() + " reversed, refund due " + refundDue);

        Map<String, Object> result = new HashMap<>();
        result.put("saleCode", sale.getSaleCode());
        result.put("status", sale.getStatus());
        result.put("refundDue", refundDue);
        return result;
    }

    private void requirePosted(Sale sale) {
        if (sale.getStatus() != DocumentStatus.POSTED) {
            throw new ValidationException("Only a posted sale can be changed");
        }
    }
}
