package com.vince.pos.sales;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.inventory.InventoryMovement;
import com.vince.pos.inventory.InventoryMovementRepository;
import com.vince.pos.inventory.MovementType;
import com.vince.pos.inventory.ProductBatch;
import com.vince.pos.inventory.ProductBatchRepository;
import com.vince.pos.salesrules.PendingCostDTO;
import com.vince.pos.salesrules.PendingCostService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PendingCostServiceTest {

    @Mock SaleItemAllocationRepository saleItemAllocationRepository;
    @Mock SaleItemRepository saleItemRepository;
    @Mock ProductBatchRepository productBatchRepository;
    @Mock InventoryMovementRepository inventoryMovementRepository;
    @Mock AuditService auditService;
    @InjectMocks
    PendingCostService service;

    private Product product() {
        Product p = new Product();
        p.setId(1L);
        p.setName("Panadol 500mg");
        return p;
    }

    private ProductBatch newBatch(int remaining, String cost) {
        ProductBatch b = new ProductBatch();
        b.setId(9L);
        b.setQuantityRemaining(remaining);
        b.setBuyPrice(new BigDecimal(cost));
        return b;
    }

    private SaleItem lineWithCost(String cost) {
        SaleItem line = new SaleItem();
        line.setCost(new BigDecimal(cost));
        return line;
    }

    private SaleItemAllocation pendingOf(long id, Product p, String saleCode, int qty) {
        Sale s = new Sale();
        s.setId(id);
        s.setSaleCode(saleCode);
        s.setDate(LocalDateTime.now());
        SaleItem line = new SaleItem();
        line.setProduct(p);
        line.setSale(s);
        return new SaleItemAllocation(id, line, null, qty, BigDecimal.ZERO);
    }

    @Test
    void aWholePendingAllocationGetsTheBatchAndItsCost() {
        Product p = product();
        ProductBatch batch = newBatch(20, "3.00");
        SaleItem line = lineWithCost("14.00");
        SaleItemAllocation pending = new SaleItemAllocation(1L, line, null, 5, BigDecimal.ZERO);
        when(saleItemAllocationRepository.findByBatchIsNullAndSaleItemProductIdOrderByIdAsc(1L))
                .thenReturn(List.of(pending));

        int settled = service.settle(p, batch, null);

        assertThat(settled).isEqualTo(5);
        assertThat(pending.getBatch()).isSameAs(batch);
        assertThat(pending.getUnitCost()).isEqualByComparingTo("3.00");
        assertThat(line.getCost()).isEqualByComparingTo("29.00");      // 14.00 + 5 x 3.00
        assertThat(line.getBatch()).isSameAs(batch);
        assertThat(batch.getQuantityRemaining()).isEqualTo(15);
        verify(productBatchRepository).save(batch);

        ArgumentCaptor<InventoryMovement> moves = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(inventoryMovementRepository, times(2)).save(moves.capture());
        InventoryMovement pendingSide = moves.getAllValues().get(0);
        InventoryMovement batchSide = moves.getAllValues().get(1);
        assertThat(pendingSide.getMovementType()).isEqualTo(MovementType.SALE_COST_SETTLED);
        assertThat(pendingSide.getBatch()).isNull();
        assertThat(pendingSide.getQuantityChange()).isEqualTo(5);
        assertThat(batchSide.getBatch()).isSameAs(batch);
        assertThat(batchSide.getQuantityChange()).isEqualTo(-5);

        verify(auditService).record(eq(AuditAction.PENDING_COST_SETTLED), eq("Product"), eq(1L),
                isNull(), contains("5 unit(s)"));
    }

    @Test
    void aPendingAllocationLargerThanTheBatchIsSplit() {
        Product p = product();
        ProductBatch batch = newBatch(3, "3.00");
        SaleItem line = lineWithCost("0.00");
        SaleItemAllocation pending = new SaleItemAllocation(1L, line, null, 5, BigDecimal.ZERO);
        when(saleItemAllocationRepository.findByBatchIsNullAndSaleItemProductIdOrderByIdAsc(1L))
                .thenReturn(List.of(pending));

        int settled = service.settle(p, batch, null);

        assertThat(settled).isEqualTo(3);
        assertThat(batch.getQuantityRemaining()).isEqualTo(0);
        assertThat(pending.getBatch()).isNull();                       // 2 are still waiting
        assertThat(pending.getQuantity()).isEqualTo(2);
        assertThat(line.getCost()).isEqualByComparingTo("9.00");

        ArgumentCaptor<SaleItemAllocation> saved = ArgumentCaptor.forClass(SaleItemAllocation.class);
        verify(saleItemAllocationRepository, times(2)).save(saved.capture());
        SaleItemAllocation settledPart = saved.getAllValues().get(1);
        assertThat(settledPart.getBatch()).isSameAs(batch);
        assertThat(settledPart.getQuantity()).isEqualTo(3);
        assertThat(settledPart.getUnitCost()).isEqualByComparingTo("3.00");
    }

    @Test
    void theOlderSaleIsSettledFirstAndTheNewerOneWaitsForTheNextPurchase() {
        Product p = product();
        ProductBatch batch = newBatch(6, "3.00");
        SaleItemAllocation older = new SaleItemAllocation(1L, lineWithCost("0.00"), null, 4, BigDecimal.ZERO);
        SaleItemAllocation newer = new SaleItemAllocation(2L, lineWithCost("0.00"), null, 4, BigDecimal.ZERO);
        when(saleItemAllocationRepository.findByBatchIsNullAndSaleItemProductIdOrderByIdAsc(1L))
                .thenReturn(List.of(older, newer));

        int settled = service.settle(p, batch, null);

        assertThat(settled).isEqualTo(6);
        assertThat(older.getBatch()).isSameAs(batch);                  // all 4 settled
        assertThat(newer.getBatch()).isNull();                         // only 2 of its 4 fitted
        assertThat(newer.getQuantity()).isEqualTo(2);
        assertThat(batch.getQuantityRemaining()).isEqualTo(0);
    }

    @Test
    void nothingChangesWhenNoSaleIsWaiting() {
        Product p = product();
        ProductBatch batch = newBatch(20, "3.00");
        when(saleItemAllocationRepository.findByBatchIsNullAndSaleItemProductIdOrderByIdAsc(1L))
                .thenReturn(List.of());

        int settled = service.settle(p, batch, null);

        assertThat(settled).isEqualTo(0);
        assertThat(batch.getQuantityRemaining()).isEqualTo(20);
        verifyNoInteractions(inventoryMovementRepository, auditService, productBatchRepository);
    }

    @Test
    void waitingSalesAreGroupedByProductWithATotal() {
        Product panadol = product();
        Product nurofen = new Product();
        nurofen.setId(2L);
        nurofen.setName("Nurofen 200mg");
        when(saleItemAllocationRepository.findByBatchIsNullOrderByIdAsc()).thenReturn(List.of(
                pendingOf(1L, panadol, "20261125-0001", 5),
                pendingOf(2L, nurofen, "20261125-0002", 2),
                pendingOf(3L, panadol, "20261125-0003", 3)));

        List<PendingCostDTO> result = service.listPending();

        assertThat(result).hasSize(2);
        PendingCostDTO first = result.get(0);
        assertThat(first.productName()).isEqualTo("Panadol 500mg");
        assertThat(first.pendingQuantity()).isEqualTo(8);
        assertThat(first.sales()).extracting(PendingCostDTO.PendingSale::saleCode)
                .containsExactly("20261125-0001", "20261125-0003");
        assertThat(result.get(1).productName()).isEqualTo("Nurofen 200mg");
        assertThat(result.get(1).pendingQuantity()).isEqualTo(2);
    }

    @Test
    void nothingIsListedWhenNothingIsWaiting() {
        when(saleItemAllocationRepository.findByBatchIsNullOrderByIdAsc()).thenReturn(List.of());

        assertThat(service.listPending()).isEmpty();
    }
}