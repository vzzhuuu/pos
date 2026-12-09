package com.vince.pos.salesrules;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.identity.User;
import com.vince.pos.inventory.InventoryMovement;
import com.vince.pos.inventory.InventoryMovementRepository;
import com.vince.pos.inventory.MovementType;
import com.vince.pos.inventory.ProductBatch;
import com.vince.pos.inventory.ProductBatchRepository;
import com.vince.pos.sales.SaleItem;
import com.vince.pos.sales.SaleItemAllocation;
import com.vince.pos.sales.SaleItemAllocationRepository;
import com.vince.pos.sales.SaleItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class PendingCostService {

    private final SaleItemAllocationRepository saleItemAllocationRepository;
    private final SaleItemRepository saleItemRepository;
    private final ProductBatchRepository productBatchRepository;
    private final InventoryMovementRepository inventoryMovementRepository;
    private final AuditService auditService;

    public PendingCostService(SaleItemAllocationRepository saleItemAllocationRepository,
                              SaleItemRepository saleItemRepository,
                              ProductBatchRepository productBatchRepository,
                              InventoryMovementRepository inventoryMovementRepository,
                              AuditService auditService) {
        this.saleItemAllocationRepository = saleItemAllocationRepository;
        this.saleItemRepository = saleItemRepository;
        this.productBatchRepository = productBatchRepository;
        this.inventoryMovementRepository = inventoryMovementRepository;
        this.auditService = auditService;
    }

    // A new batch has just been received. Sales made before its purchase was entered take their
    // batch and cost from it, oldest sale first. Returns how many base units were settled.
    @Transactional
    public int settle(Product product, ProductBatch batch, User user) {
        List<SaleItemAllocation> pending = saleItemAllocationRepository
                .findByBatchIsNullAndSaleItemProductIdOrderByIdAsc(product.getId());

        int settled = 0;
        for (SaleItemAllocation allocation : pending) {
            if (batch.getQuantityRemaining() <= 0) break;

            int take = Math.min(allocation.getQuantity(), batch.getQuantityRemaining());
            SaleItem line = allocation.getSaleItem();

            if (take == allocation.getQuantity()) {
                allocation.setBatch(batch);
                allocation.setUnitCost(batch.getBuyPrice());
                saleItemAllocationRepository.save(allocation);
            } else {
                // only part of it fits in this batch: the rest stays pending for the next purchase
                allocation.setQuantity(allocation.getQuantity() - take);
                saleItemAllocationRepository.save(allocation);
                saleItemAllocationRepository.save(
                        new SaleItemAllocation(null, line, batch, take, batch.getBuyPrice()));
            }

            line.setCost(line.getCost().add(batch.getBuyPrice().multiply(BigDecimal.valueOf(take))));
            if (line.getBatch() == null) line.setBatch(batch);
            saleItemRepository.save(line);

            batch.setQuantityRemaining(batch.getQuantityRemaining() - take);

            // Net zero for the product, correct for the batch
            record(product, null, line, user, take);
            record(product, batch, line, user, -take);
            settled += take;
        }

        if (settled > 0) {
            productBatchRepository.save(batch);
            auditService.record(AuditAction.PENDING_COST_SETTLED, "Product", product.getId(), null,
                    settled + " unit(s) of " + product.getName()
                            + " sold before the purchase was entered, now costed from batch "
                            + batch.getId() + " at " + batch.getBuyPrice());
        }
        return settled;
    }

    private void record(Product product, ProductBatch batch, SaleItem line, User user, int change) {
        InventoryMovement m = new InventoryMovement();
        m.setProduct(product);
        m.setBatch(batch);
        m.setMovementType(MovementType.SALE_COST_SETTLED);
        m.setQuantityChange(change);
        m.setUnitCost(batch == null ? null : batch.getBuyPrice());
        m.setReferenceType("SALE_ITEM");
        m.setReferenceId(line.getId());
        m.setUser(user);
        m.setNote("Sale made before the purchase was entered");
        inventoryMovementRepository.save(m);
    }

    // Sales made before their purchase was entered, grouped by product, oldest first
    @Transactional(readOnly = true)
    public List<PendingCostDTO> listPending() {
        Map<Long, List<SaleItemAllocation>> byProduct = new LinkedHashMap<>();
        for (SaleItemAllocation a : saleItemAllocationRepository.findByBatchIsNullOrderByIdAsc()) {
            byProduct.computeIfAbsent(a.getSaleItem().getProduct().getId(), k -> new ArrayList<>()).add(a);
        }

        List<PendingCostDTO> result = new ArrayList<>();
        for (List<SaleItemAllocation> group : byProduct.values()) {
            Product product = group.get(0).getSaleItem().getProduct();
            int total = group.stream().mapToInt(SaleItemAllocation::getQuantity).sum();
            List<PendingCostDTO.PendingSale> sales = group.stream()
                    .map(a -> new PendingCostDTO.PendingSale(
                            a.getSaleItem().getSale().getId(),
                            a.getSaleItem().getSale().getSaleCode(),
                            a.getSaleItem().getSale().getDate(),
                            a.getQuantity()))
                    .toList();
            result.add(new PendingCostDTO(product.getId(), product.getName(), total, sales));
        }
        return result;
    }
}