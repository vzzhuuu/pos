package com.vince.pos.purchasing;

import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.catalog.ProductUnit;
import com.vince.pos.catalog.ProductUnitRepository;
import com.vince.pos.inventory.InventoryMovement;
import com.vince.pos.inventory.InventoryMovementRepository;
import com.vince.pos.inventory.MovementType;
import com.vince.pos.inventory.ProductBatch;
import com.vince.pos.inventory.ProductBatchRepository;
import com.vince.pos.audit.AuditService;
import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.identity.User;
import com.vince.pos.salesrules.PendingCostService;
import com.vince.pos.shared.DocumentStatus;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchaseServiceTest {

    @Mock private PurchaseRepository purchaseRepository;
    @Mock private PurchaseItemRepository purchaseItemRepository;
    @Mock private ProductBatchRepository productBatchRepository;
    @Mock private ProductRepository productRepository;
    @Mock private ProductUnitRepository productUnitRepository;
    @Mock private InventoryMovementRepository inventoryMovementRepository;
    @Mock private AuditService auditService;
    @Mock private CurrentUserService currentUserService;
    @Mock private PendingCostService pendingCostService;
    @Mock private ApplicationEventPublisher events;

    @InjectMocks private PurchaseService purchaseService;

    @Test
    void batchCostIsPerBaseUnitAndAMovementIsRecorded() {
        Product product = new Product();
        product.setId(1L);
        product.setStock(0);

        ProductUnit carton = new ProductUnit();
        carton.setId(7L);
        carton.setConversionFactor(12);

        PurchaseItem item = new PurchaseItem();
        item.setProduct(product);
        ProductUnit reference = new ProductUnit();
        reference.setId(7L);
        item.setProductUnit(reference);
        item.setQuantity(2);                                  // 2 cartons
        item.setBuyPrice(new BigDecimal("24.00"));            // per carton

        when(purchaseRepository.save(any(Purchase.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productUnitRepository.findById(7L)).thenReturn(Optional.of(carton));
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(currentUserService.require()).thenReturn(new User());

        Purchase header = new Purchase();
        header.setStatus(DocumentStatus.REVERSED);   // pretend the browser tried to sneak this in

        purchaseService.createWithItems(new PurchaseRequestDTO(header, List.of(item)));

        assertThat(header.getStatus()).isEqualTo(DocumentStatus.POSTED);
        ArgumentCaptor<ProductBatch> batchCaptor = ArgumentCaptor.forClass(ProductBatch.class);
        verify(productBatchRepository).save(batchCaptor.capture());
        ProductBatch batch = batchCaptor.getValue();
        assertThat(batch.getQuantity()).isEqualTo(24);
        assertThat(batch.getQuantityRemaining()).isEqualTo(24);
        assertThat(batch.getBuyPrice()).isEqualByComparingTo("2.0000");   // 24.00 / 12
        assertThat(product.getStock()).isEqualTo(24);

        ArgumentCaptor<InventoryMovement> movementCaptor = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(inventoryMovementRepository).save(movementCaptor.capture());
        assertThat(movementCaptor.getValue().getMovementType()).isEqualTo(MovementType.PURCHASE);
        assertThat(movementCaptor.getValue().getQuantityChange()).isEqualTo(24);
        verify(pendingCostService).settle(any(), any(), any());
    }
}