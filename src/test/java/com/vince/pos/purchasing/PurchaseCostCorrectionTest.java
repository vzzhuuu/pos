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
import com.vince.pos.partners.SupplierRepository;
import com.vince.pos.salesrules.PendingCostService;
import com.vince.pos.salesrules.SaleCostCorrectionService;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchaseCostCorrectionTest {

    @Mock PurchaseRepository purchaseRepository;
    @Mock PurchaseItemRepository purchaseItemRepository;
    @Mock ProductBatchRepository productBatchRepository;
    @Mock ProductRepository productRepository;
    @Mock ProductUnitRepository productUnitRepository;
    @Mock InventoryMovementRepository inventoryMovementRepository;
    @Mock AuditService auditService;
    @Mock CurrentUserService currentUserService;
    @Mock PendingCostService pendingCostService;
    @Mock SupplierRepository supplierRepository;
    @Mock SaleCostCorrectionService saleCostCorrectionService;
    @Mock ApplicationEventPublisher events;
    @InjectMocks PurchaseService service;

    private Purchase purchase;
    private PurchaseItem item;
    private ProductBatch batch;

    @BeforeEach
    void setUp() {
        purchase = new Purchase();
        purchase.setId(5L);
        purchase.setStatus(DocumentStatus.POSTED);

        Product product = new Product();
        product.setId(1L);
        product.setName("Panadol 500mg");

        item = new PurchaseItem();
        item.setId(50L);
        item.setPurchase(purchase);
        item.setProduct(product);
        item.setQuantity(2);                                   // 2 cartons of 12
        item.setBuyPrice(new BigDecimal("24.00"));             // per carton

        batch = new ProductBatch();
        batch.setId(150L);
        batch.setProduct(product);
        batch.setPurchaseItem(item);
        batch.setQuantity(24);
        batch.setQuantityRemaining(20);
        batch.setBuyPrice(new BigDecimal("2.0000"));           // per base unit
    }

    @Test
    void correctingTheCostRestatesTheBatchTheSoldUnitsAndTheLedger() {
        when(purchaseRepository.findById(5L)).thenReturn(Optional.of(purchase));
        when(purchaseItemRepository.findById(50L)).thenReturn(Optional.of(item));
        when(productBatchRepository.findByPurchaseItemId(50L)).thenReturn(List.of(batch));
        when(currentUserService.require()).thenReturn(mock(User.class));
        when(saleCostCorrectionService.applyCostChange(eq(batch), any())).thenReturn(4);

        item.setSubtotal(new BigDecimal("48.00"));
        purchase.setTotalAmount(new BigDecimal("100.00"));
        service.correctCost(5L, 50L, new BigDecimal("30.00"), "invoice said 30");

        assertThat(item.getBuyPrice()).isEqualByComparingTo("30.00");
        assertThat(batch.getBuyPrice()).isEqualByComparingTo("2.5000");   // 30.00 / 12

        ArgumentCaptor<BigDecimal> change = ArgumentCaptor.forClass(BigDecimal.class);
        verify(saleCostCorrectionService).applyCostChange(eq(batch), change.capture());
        assertThat(change.getValue()).isEqualByComparingTo("0.5000");

        ArgumentCaptor<InventoryMovement> movement = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(inventoryMovementRepository).save(movement.capture());
        assertThat(movement.getValue().getMovementType()).isEqualTo(MovementType.COST_CORRECTION);
        assertThat(movement.getValue().getQuantityChange()).isEqualTo(0);
        assertThat(movement.getValue().getUnitCost()).isEqualByComparingTo("2.5000");
        assertThat(item.getSubtotal()).isEqualByComparingTo("60.00");
        assertThat(purchase.getTotalAmount()).isEqualByComparingTo("112.00");

        verify(events).publishEvent(new PurchaseTotalChanged(5L, new BigDecimal("112.00")));
        verify(auditService).record(eq(AuditAction.PURCHASE_COST_CORRECTED), eq("Purchase"), eq(5L),
                eq("invoice said 30"), contains("Panadol 500mg"));
    }

    @Test
    void anUnchangedCostIsRefused() {
        when(purchaseRepository.findById(5L)).thenReturn(Optional.of(purchase));
        when(purchaseItemRepository.findById(50L)).thenReturn(Optional.of(item));

        assertThatThrownBy(() -> service.correctCost(5L, 50L, new BigDecimal("24.00"), "same"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("unchanged");

        verifyNoInteractions(saleCostCorrectionService, inventoryMovementRepository, auditService);
    }

    @Test
    void correctingNeedsAReason() {
        assertThatThrownBy(() -> service.correctCost(5L, 50L, new BigDecimal("30.00"), " "))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("reason");

        verifyNoInteractions(purchaseRepository);
    }

    @Test
    void theNewPriceMustBePositive() {
        assertThatThrownBy(() -> service.correctCost(5L, 50L, BigDecimal.ZERO, "typo"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("greater than 0");

        verifyNoInteractions(purchaseRepository);
    }

    @Test
    void aReversedPurchaseCannotBeCorrected() {
        purchase.setStatus(DocumentStatus.REVERSED);
        when(purchaseRepository.findById(5L)).thenReturn(Optional.of(purchase));

        assertThatThrownBy(() -> service.correctCost(5L, 50L, new BigDecimal("30.00"), "late"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("posted");

        verifyNoInteractions(purchaseItemRepository, saleCostCorrectionService);
    }

    @Test
    void aLineFromAnotherPurchaseIsRefused() {
        Purchase other = new Purchase();
        other.setId(9L);
        item.setPurchase(other);
        when(purchaseRepository.findById(5L)).thenReturn(Optional.of(purchase));
        when(purchaseItemRepository.findById(50L)).thenReturn(Optional.of(item));

        assertThatThrownBy(() -> service.correctCost(5L, 50L, new BigDecimal("30.00"), "wrong line"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("does not belong");

        verifyNoInteractions(saleCostCorrectionService, inventoryMovementRepository, auditService);
    }
}