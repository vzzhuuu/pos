package com.vince.pos.purchasing;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.catalog.ProductUnitRepository;
import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.identity.User;
import com.vince.pos.inventory.InventoryMovement;
import com.vince.pos.inventory.InventoryMovementRepository;
import com.vince.pos.inventory.MovementType;
import com.vince.pos.inventory.ProductBatch;
import com.vince.pos.inventory.ProductBatchRepository;
import com.vince.pos.salesrules.PendingCostService;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchaseCorrectionTest {

    @Mock PurchaseRepository purchaseRepository;
    @Mock PurchaseItemRepository purchaseItemRepository;
    @Mock ProductBatchRepository productBatchRepository;
    @Mock ProductRepository productRepository;
    @Mock ProductUnitRepository productUnitRepository;
    @Mock InventoryMovementRepository inventoryMovementRepository;
    @Mock AuditService auditService;
    @Mock CurrentUserService currentUserService;
    @Mock PendingCostService pendingCostService;
    @Mock
    ApplicationEventPublisher events;
    @InjectMocks PurchaseService service;

    private Purchase purchase;
    private Product product;

    @BeforeEach
    void setUp() {
        purchase = new Purchase();
        purchase.setId(5L);
        purchase.setTotalAmount(new BigDecimal("60.00"));
        purchase.setStatus(DocumentStatus.POSTED);

        product = new Product();
        product.setId(1L);
        product.setName("Panadol 500mg");
        product.setStock(35);
    }

    private PurchaseItem item(long id) {
        PurchaseItem i = new PurchaseItem();
        i.setId(id);
        i.setPurchase(purchase);
        i.setProduct(product);
        return i;
    }

    private ProductBatch batchOf(PurchaseItem item, int quantity, int remaining) {
        ProductBatch b = new ProductBatch();
        b.setId(item.getId() + 100);
        b.setProduct(product);
        b.setPurchaseItem(item);
        b.setQuantity(quantity);
        b.setQuantityRemaining(remaining);
        b.setBuyPrice(new BigDecimal("3.00"));
        return b;
    }

    @Test
    void reversingAnUnusedPurchaseTakesItsStockBackOutAndKeepsTheRecord() {
        PurchaseItem item = item(50);
        ProductBatch batch = batchOf(item, 20, 20);
        when(purchaseRepository.findById(5L)).thenReturn(Optional.of(purchase));
        when(purchaseItemRepository.findByPurchaseId(5L)).thenReturn(List.of(item));
        when(productBatchRepository.findByPurchaseItemId(50L)).thenReturn(List.of(batch));
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(currentUserService.require()).thenReturn(mock(User.class));

        Purchase result = service.reversePurchase(5L, "entered twice");

        assertThat(result.getStatus()).isEqualTo(DocumentStatus.REVERSED);
        assertThat(batch.getQuantityRemaining()).isEqualTo(0);
        assertThat(batch.getQuantity()).isEqualTo(20);          // what was received stays on record
        assertThat(product.getStock()).isEqualTo(15);

        ArgumentCaptor<InventoryMovement> movement = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(inventoryMovementRepository).save(movement.capture());
        assertThat(movement.getValue().getMovementType()).isEqualTo(MovementType.PURCHASE_REVERSAL);
        assertThat(movement.getValue().getQuantityChange()).isEqualTo(-20);
        assertThat(movement.getValue().getBatch()).isSameAs(batch);

        verify(auditService).record(eq(AuditAction.PURCHASE_REVERSED), eq("Purchase"), eq(5L),
                eq("entered twice"), contains("1 batch"));
        verify(events).publishEvent(new PurchaseReversed(5L));
    }

    @Test
    void aPurchaseWhoseStockHasBeenUsedIsRefusedAndNothingChanges() {
        PurchaseItem item = item(50);
        ProductBatch batch = batchOf(item, 20, 15);
        when(purchaseRepository.findById(5L)).thenReturn(Optional.of(purchase));
        when(purchaseItemRepository.findByPurchaseId(5L)).thenReturn(List.of(item));
        when(productBatchRepository.findByPurchaseItemId(50L)).thenReturn(List.of(batch));

        assertThatThrownBy(() -> service.reversePurchase(5L, "wrong cost"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("already been used")
                .hasMessageContaining("15 of 20");

        assertThat(purchase.getStatus()).isEqualTo(DocumentStatus.POSTED);
        assertThat(batch.getQuantityRemaining()).isEqualTo(15);
        verify(productRepository, never()).save(any());
        verifyNoInteractions(inventoryMovementRepository, auditService);
    }

    @Test
    void oneUsedBatchStopsTheWholeReversalBeforeAnythingIsTouched() {
        PurchaseItem first = item(50);
        PurchaseItem second = item(51);
        ProductBatch unused = batchOf(first, 20, 20);
        ProductBatch used = batchOf(second, 10, 4);
        when(purchaseRepository.findById(5L)).thenReturn(Optional.of(purchase));
        when(purchaseItemRepository.findByPurchaseId(5L)).thenReturn(List.of(first, second));
        when(productBatchRepository.findByPurchaseItemId(50L)).thenReturn(List.of(unused));
        when(productBatchRepository.findByPurchaseItemId(51L)).thenReturn(List.of(used));

        assertThatThrownBy(() -> service.reversePurchase(5L, "wrong supplier"))
                .isInstanceOf(ValidationException.class);

        assertThat(unused.getQuantityRemaining()).isEqualTo(20);   // the clean batch was left alone too
        assertThat(product.getStock()).isEqualTo(35);
        verify(productRepository, never()).save(any());
    }

    @Test
    void reversingNeedsAReason() {
        assertThatThrownBy(() -> service.reversePurchase(5L, "  "))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("reason");

        verifyNoInteractions(purchaseRepository);
    }

    @Test
    void aPurchaseCannotBeReversedTwice() {
        purchase.setStatus(DocumentStatus.REVERSED);
        when(purchaseRepository.findById(5L)).thenReturn(Optional.of(purchase));

        assertThatThrownBy(() -> service.reversePurchase(5L, "again"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("posted");

        verifyNoInteractions(purchaseItemRepository, productBatchRepository);
    }
}