package com.vince.pos.sales;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.catalog.ProductUnit;
import com.vince.pos.catalog.ProductUnitRepository;
import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.inventory.*;
import com.vince.pos.partners.Customer;
import com.vince.pos.partners.CustomerRepository;
import com.vince.pos.payments.*;
import com.vince.pos.payments.debts.Debt;
import com.vince.pos.payments.debts.DebtRepository;
import com.vince.pos.payments.receipts.PaymentService;
import com.vince.pos.salesrules.NegativeStockOverrideService;
import com.vince.pos.salesrules.PriceOverrideService;
import com.vince.pos.settings.Settings;
import com.vince.pos.settings.SettingsRepository;
import com.vince.pos.shared.DocumentNumberService;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.IdempotencyKeys;
import com.vince.pos.shared.exception.ValidationException;
import com.vince.pos.shared.Money;
import com.vince.pos.shared.PageResponse;
import com.vince.pos.shared.SaleCodes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.PageRequest;


import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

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
    private final CustomerRepository customerRepository;
    private final SettingsRepository settingsRepository;
    private final PriceOverrideService priceOverrideService;
    private final NegativeStockOverrideService negativeStockOverrideService;
    private final CurrentUserService currentUserService;
    private final PaymentService paymentService;

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final int MAX_PAGE_SIZE = 100;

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
                       DocumentNumberService documentNumberService,
                       CustomerRepository customerRepository,
                       SettingsRepository settingsRepository,
                       PriceOverrideService priceOverrideService,
                       NegativeStockOverrideService negativeStockOverrideService,
                       CurrentUserService currentUserService,
                       PaymentService paymentService
    ) {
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
        this.customerRepository = customerRepository;
        this.settingsRepository = settingsRepository;
        this.priceOverrideService = priceOverrideService;
        this.negativeStockOverrideService = negativeStockOverrideService;
        this.currentUserService = currentUserService;
        this.paymentService = paymentService;
    }

    // One page of sales, newest first. month is "2026-11" or blank for all time.
    public PageResponse<Sale> search(String month, String text, int page, int size) {
        LocalDateTime from = LocalDateTime.of(1900, 1, 1, 0, 0);
        LocalDateTime to = LocalDateTime.of(3000, 1, 1, 0, 0);
        if (month != null && !month.isBlank()) {
            try {
                YearMonth ym = YearMonth.parse(month.trim());
                from = ym.atDay(1).atStartOfDay();
                to = ym.plusMonths(1).atDay(1).atStartOfDay();
            } catch (DateTimeParseException e) {
                throw new ValidationException("Month must look like 2026-11");
            }
        }
        String q = text == null ? "" : text.trim().toLowerCase();
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);
        return PageResponse.of(saleRepository.search(from, to, q, PageRequest.of(safePage, safeSize)));
    }

    public Sale getBySaleCode(String saleCode) {
        return saleRepository.findBySaleCode(saleCode)
                .orElseThrow(() -> new ValidationException("No sale found with code " + saleCode));
    }

    public Sale getById(Long id) {
        return saleRepository.findById(id).orElseThrow();
    }

    // Loads the full unit (the JSON only carries its id), and stamps the line with how many base units
    // one sold unit is worth right now. The browser can't choose this, and later changes to the unit
    // never touch the line.
    private int resolveConversionFactor(SaleItem item) {
        int factor = 1;
        if (item.getProductUnit() != null && item.getProductUnit().getId() != null) {
            ProductUnit fullUnit = productUnitRepository.findById(item.getProductUnit().getId()).orElseThrow();
            item.setProductUnit(fullUnit);
            factor = fullUnit.getConversionFactor();
        }
        item.setConversionFactor(factor);
        return factor;
    }

    // Takes `quantity` base units for a sale line from sellable batches, earliest expiry first (FEFO).
    // Writes one allocation (batch, quantity, cost) and one ledger movement per batch used.
    // Blocks the sale if there isn't enough unexpired stock. The item must already be saved.
    private void allocateStock(SaleItem item, int quantity, SaleRequestDTO request) {
        Product product = productRepository.findById(item.getProduct().getId()).orElseThrow();
        List<ProductBatch> batches = productBatchRepository
                .findSellableBatchesFefo(product.getId(), LocalDateTime.now());

        int available = batches.stream().mapToInt(ProductBatch::getQuantityRemaining).sum();
        int shortage = Math.max(0, quantity - available);
        if (shortage > 0) {
            String detail = product.getName() + ": need " + quantity + ", only " + available + " available";
            if (!request.isAllowNegativeStock()) {
                // Never silently reduced: the person sees the numbers and decides
                throw new ValidationException("Not enough stock for " + detail
                        + " (expired stock excluded). Short by " + shortage);
            }
            negativeStockOverrideService.authorise(request.getApproval(), request.getNegativeStockReason());
            negativeStockOverrideService.record(item.getSale().getId(), request.getNegativeStockReason(),
                    detail + ", " + shortage + " beyond stock (cost pending)");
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

        // Whatever the batches couldn't cover has no batch and no cost yet: the next purchase settles it
        if (remaining > 0) {
            saleItemAllocationRepository.save(
                    new SaleItemAllocation(null, item, null, remaining, BigDecimal.ZERO));
            recordMovement(product, null, item, MovementType.SALE, -remaining);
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
        movement.setUnitCost(batch == null ? null : batch.getBuyPrice());
        movement.setReferenceType("SALE_ITEM");
        movement.setReferenceId(item.getId());
        movement.setUser(item.getSale().getUser());
        inventoryMovementRepository.save(movement);
    }

    @Transactional
    public Sale createWithItems(SaleRequestDTO request) {
        return postSale(request, null);
    }

    /** Posts a sale. A fixed code is used for corrected sales; otherwise the next number is taken. */
    private Sale postSale(SaleRequestDTO request, String fixedCode) {
        // The same key twice means the browser repeated itself: hand back the sale already made
        String key = IdempotencyKeys.clean(request.getSale().getIdempotencyKey());
        request.getSale().setIdempotencyKey(key);
        if (key != null) {
            Optional<Sale> already = saleRepository.findByIdempotencyKey(key);
            if (already.isPresent()) return already.get();
        }

        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new ValidationException("A sale needs at least one item");
        }
        for (SaleItem item : request.getItems()) {
            validateSaleItemData(item);
        }
        // A changed price or any discount needs PRICE_OVERRIDE: own permission or a manager's PIN
        List<String> overrides = priceOverrideService.authorise(
                request.getSale(), request.getItems(), request.getOverallDiscount(), request.getApproval());
        priceSale(request.getSale(), request.getItems(), request.getOverallDiscount());
        validateSale(request.getSale());

        // Number and status are decided by the server, never by the browser
        Sale newSale = request.getSale();
        newSale.setSaleCode(fixedCode != null ? fixedCode : documentNumberService.nextSaleCode(LocalDateTime.now()));
        newSale.setDate(LocalDateTime.now());   // the till's clock is never trusted
        newSale.setStatus(DocumentStatus.POSTED);
        newSale.setReversalOfId(null);
        newSale.setUser(currentUserService.require());

        Sale sale = saleRepository.save(request.getSale());
        priceOverrideService.record(sale.getId(), overrides);

        for (SaleItem item : request.getItems()) {
            item.setSale(sale);
            item.setCost(BigDecimal.ZERO);   // never trust a cost sent from the browser

            int baseUnitsToDeduct = item.getQuantity() * resolveConversionFactor(item);

            saleItemRepository.save(item);            // save first: allocations need the item's id
            allocateStock(item, baseUnitsToDeduct, request);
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

        int factor = item.getConversionFactor();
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

        // Remember what the sale looked like before this return
        Sale sale = item.getSale();
        List<SaleItem> lines = saleItemRepository.findBySaleId(sale.getId());
        BigDecimal oldLineDiscounts = lineDiscountsOf(lines);
        BigDecimal oldAfterLines = grossOf(lines).subtract(oldLineDiscounts);
        BigDecimal oldSharedDiscount = sale.getDiscount().subtract(oldLineDiscounts);   // customer + overall discount
        BigDecimal oldNet = oldAfterLines.subtract(oldSharedDiscount);

        // The line shrinks, and its discount shrinks with it (the discount per unit stays the same)
        int oldQty = item.getQuantity();
        int newQty = oldQty - request.getReturnQuantity();
        item.setDiscount(Money.round(item.getDiscount()
                .multiply(BigDecimal.valueOf(newQty))
                .divide(BigDecimal.valueOf(oldQty), 6, RoundingMode.HALF_UP)));
        item.setQuantity(newQty);
        item.setSubtotal(Money.round(item.getUnitPrice()
                .multiply(BigDecimal.valueOf(newQty))
                .subtract(item.getDiscount())));
        saleItemRepository.save(item);

        // The shared discount and the tax shrink in proportion to the goods that remain
        BigDecimal newLineDiscounts = lineDiscountsOf(lines);
        BigDecimal newAfterLines = grossOf(lines).subtract(newLineDiscounts);
        BigDecimal newShared = oldAfterLines.signum() == 0 ? BigDecimal.ZERO
                : Money.round(oldSharedDiscount.multiply(newAfterLines)
                .divide(oldAfterLines, 6, RoundingMode.HALF_UP));
        BigDecimal newNet = newAfterLines.subtract(newShared);
        BigDecimal newTax = oldNet.signum() == 0 ? BigDecimal.ZERO
                : Money.round(sale.getTax().multiply(newNet).divide(oldNet, 6, RoundingMode.HALF_UP));

        sale.setTotal(Money.round(grossOf(lines)));
        sale.setDiscount(Money.round(newLineDiscounts.add(newShared)));
        sale.setTax(newTax);
        sale.setFinalAmount(Money.round(newNet.add(newTax)));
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
                        ProductBatch b = a.getBatch();
                        ai.put("batchId", b == null ? null : b.getId());
                        ai.put("quantity", a.getQuantity());
                        ai.put("batchExpiryDate", b == null ? null : b.getExpiryDate());
                        ai.put("expired", b != null && b.getExpiryDate() != null
                                && b.getExpiryDate().isBefore(LocalDateTime.now()));
                        ai.put("costPending", b == null);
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
    public Map<String, Object> editSale(EditSaleRequestDTO request) {
        if (request.getReason() == null || request.getReason().isBlank()) {
            throw new ValidationException("A reason is required to correct a sale");
        }

        Sale original = getById(request.getSaleId());
        requirePosted(original);

        // Step 1: cancel the original (also checks the reason and gives back stock and debt)
        Map<String, Object> reversal = reverseSale(request.getSaleId(), request.getReason());
        BigDecimal alreadyPaid = (BigDecimal) reversal.get("refundDue");

        // Step 2: build the corrected sale. Prices and totals are worked out by createWithItems.
        List<SaleItem> items = request.getItems();
        for (SaleItem item : items) {
            item.setId(null);   // always a brand new line
        }

        Sale input = request.getUpdatedSale();
        Sale replacement = new Sale();
        replacement.setUser(original.getUser());
        replacement.setCustomer(original.getCustomer());
        replacement.setPaymentStatus(input.getPaymentStatus());
        replacement.setPaymentTerm(input.getPaymentTerm());

        BigDecimal overall = request.getOverallDiscount() == null
                ? BigDecimal.ZERO : request.getOverallDiscount();
        Sale created = postSale(new SaleRequestDTO(replacement, new ArrayList<>(items),
                overall, request.getApproval(), request.isAllowNegativeStock(),
                request.getNegativeStockReason()), SaleCodes.nextRevision(original.getSaleCode()));
        created.setDate(original.getDate());
        created.setReversalOfId(original.getId());
        created.setModified(true);

        // Step 3: money already paid moves across to the new sale's debt
        Optional<Debt> newDebt = debtRepository.findBySaleId(created.getId());
        if (newDebt.isPresent() && alreadyPaid.signum() > 0) {
            Debt debt = newDebt.get();
            BigDecimal carried = alreadyPaid.min(debt.getAmountOwed());
            debt.setAmountPaid(carried);
            // The receipts follow the money: their allocations move to the corrected sale's debt
            debtRepository.findBySaleId(original.getId())
                    .ifPresent(oldDebt -> paymentService.moveAllocations(oldDebt, debt, carried));
            if (carried.compareTo(debt.getAmountOwed()) == 0) {
                debt.setPaymentStatus(PaymentStatus.SETTLED);
                created.setPaymentStatus(PaymentStatus.SETTLED);
            }
            debtRepository.save(debt);
        }
        saleRepository.save(created);

        auditService.record(AuditAction.SALE_EDITED, "Sale", original.getId(), request.getReason(),
                "Sale " + original.getSaleCode() + " replaced by " + created.getSaleCode());

        Map<String, Object> result = new HashMap<>();
        result.put("newSaleId", created.getId());
        result.put("newSaleCode", created.getSaleCode());
        result.put("alreadyPaid", alreadyPaid);
        result.put("newTotal", created.getFinalAmount());
        result.put("balance", created.getFinalAmount().subtract(alreadyPaid));   // positive: customer owes more, negative: refund
        return result;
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
            ProductBatch batch = allocation.getBatch();   // null = sold before its purchase was entered
            boolean expired = batch != null && batch.getExpiryDate() != null
                    && batch.getExpiryDate().isBefore(now);

            if (!(skipExpired && expired)) {
                if (batch != null) {
                    batch.setQuantityRemaining(batch.getQuantityRemaining() + portion);
                    productBatchRepository.save(batch);
                }
                recordMovement(product, batch, item, type, portion);
                restocked += portion;
                // cost leaves the line only when stock really goes back; refunded expired goods stay a loss.
                // A pending part has unit cost 0, so nothing leaves the line for it.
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
        if (item.getQuantity() <= 0)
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
            int factor = item.getConversionFactor();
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

    /** Works out every money field of a new sale from its lines. Totals sent by the browser are ignored. */
    private void priceSale(Sale sale, List<SaleItem> items, BigDecimal overallDiscount) {
        BigDecimal gross = BigDecimal.ZERO;
        BigDecimal lineDiscounts = BigDecimal.ZERO;
        for (SaleItem item : items) {
            item.setUnitPrice(Money.round(item.getUnitPrice()));
            item.setDiscount(Money.round(item.getDiscount()));
            BigDecimal lineGross = item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
            item.setSubtotal(Money.round(lineGross.subtract(item.getDiscount())));
            gross = gross.add(lineGross);
            lineDiscounts = lineDiscounts.add(item.getDiscount());
        }
        BigDecimal afterLineDiscounts = gross.subtract(lineDiscounts);

        // the customer's discount comes from the customer record, not from the browser
        BigDecimal customerDiscount = BigDecimal.ZERO;
        if (sale.getCustomer() != null && sale.getCustomer().getId() != null) {
            Customer customer = customerRepository.findById(sale.getCustomer().getId()).orElseThrow();
            BigDecimal percent = customer.getDiscountPercentage();
            if (percent != null) {
                customerDiscount = Money.round(afterLineDiscounts.multiply(percent).divide(HUNDRED));
            }
        }

        BigDecimal overall = overallDiscount == null ? BigDecimal.ZERO : Money.round(overallDiscount);
        BigDecimal afterTwoLayers = afterLineDiscounts.subtract(customerDiscount);
        if (overall.signum() < 0 || overall.compareTo(afterTwoLayers) > 0) {
            throw new ValidationException("Overall discount cannot exceed the amount being sold");
        }
        BigDecimal afterAllDiscounts = afterTwoLayers.subtract(overall);

        BigDecimal taxPercent = settingsRepository.findAll().stream().findFirst()
                .map(Settings::getTaxPercentage).orElse(BigDecimal.ZERO);
        BigDecimal tax = Money.round(afterAllDiscounts.multiply(taxPercent).divide(HUNDRED));

        sale.setTotal(Money.round(gross));
        sale.setDiscount(Money.round(lineDiscounts.add(customerDiscount).add(overall)));
        sale.setTax(tax);
        sale.setFinalAmount(Money.round(afterAllDiscounts.add(tax)));
    }

    private BigDecimal grossOf(List<SaleItem> lines) {
        return lines.stream()
                .map(l -> l.getUnitPrice().multiply(BigDecimal.valueOf(l.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal lineDiscountsOf(List<SaleItem> lines) {
        return lines.stream().map(SaleItem::getDiscount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
