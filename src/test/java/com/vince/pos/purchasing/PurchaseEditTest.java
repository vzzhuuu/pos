package com.vince.pos.purchasing;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.catalog.ProductUnitRepository;
import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.inventory.InventoryMovementRepository;
import com.vince.pos.inventory.ProductBatch;
import com.vince.pos.inventory.ProductBatchRepository;
import com.vince.pos.partners.Supplier;
import com.vince.pos.partners.SupplierRepository;
import com.vince.pos.salesrules.PendingCostService;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PurchaseEditTest {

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
    @Mock ApplicationEventPublisher events;
    @InjectMocks PurchaseService service;

    private Purchase purchase;
    private Product product;
    private PurchaseItem item;
    private ProductBatch batch;

    private Supplier supplier(long id, String name) {
        Supplier s = new Supplier();
        s.setId(id);
        s.setName(name);
        return s;
    }

    @BeforeEach
    void setUp() {
        purchase = new Purchase();
        purchase.setId(5L);
        purchase.setStatus(DocumentStatus.POSTED);
        purchase.setSupplier(supplier(1L, "Southern Pharma Supplies"));
        purchase.setDate(LocalDateTime.of(2026, 11, 1, 9, 0));

        product = new Product();
        product.setId(1L);
        product.setName("Panadol 500mg");

        item = new PurchaseItem();
        item.setId(50L);
        item.setPurchase(purchase);
        item.setProduct(product);
        item.setExpiryDate(LocalDateTime.of(2027, 3, 1, 0, 0));

        batch = new ProductBatch();
        batch.setId(150L);
        batch.setProduct(product);
        batch.setPurchaseItem(item);
        batch.setExpiryDate(item.getExpiryDate());
    }

    @Test
    void editingSupplierAndDateChangesThePurchaseAndItsBatches() {
        Supplier newSupplier = supplier(2L, "Metro Wholesale Medical");
        LocalDateTime newDate = LocalDateTime.of(2026, 10, 30, 14, 0);
        when(purchaseRepository.findById(5L)).thenReturn(Optional.of(purchase));
        when(supplierRepository.findById(2L)).thenReturn(Optional.of(newSupplier));
        when(purchaseItemRepository.findByPurchaseId(5L)).thenReturn(List.of(item));
        when(productBatchRepository.findByPurchaseItemId(50L)).thenReturn(List.of(batch));

        PurchaseHeaderEditDTO request = new PurchaseHeaderEditDTO();
        request.setSupplierId(2L);
        request.setDate(newDate);
        request.setReason("wrong supplier picked");

        Purchase result = service.editHeader(5L, request);

        assertThat(result.getSupplier()).isSameAs(newSupplier);
        assertThat(result.getDate()).isEqualTo(newDate);
        assertThat(batch.getSupplier()).isSameAs(newSupplier);
        assertThat(batch.getPurchaseDate()).isEqualTo(newDate);
        verify(productBatchRepository).save(batch);
        verify(auditService).record(eq(AuditAction.PURCHASE_EDITED), eq("Purchase"), eq(5L),
                eq("wrong supplier picked"), contains("Metro Wholesale Medical"));
        verify(events).publishEvent(new PurchaseSupplierChanged(5L, 2L));
    }

    @Test
    void sendingTheSameSupplierAgainDoesNotAnnounceASupplierChange() {
        LocalDateTime newDate = LocalDateTime.of(2026, 10, 30, 14, 0);
        when(purchaseRepository.findById(5L)).thenReturn(Optional.of(purchase));
        when(supplierRepository.findById(1L)).thenReturn(Optional.of(supplier(1L, "Southern Pharma Supplies")));

        PurchaseHeaderEditDTO request = new PurchaseHeaderEditDTO();
        request.setSupplierId(1L);          // the supplier it already has
        request.setDate(newDate);
        request.setReason("wrong date");

        service.editHeader(5L, request);

        verify(events, never()).publishEvent(any(PurchaseSupplierChanged.class));
    }

    @Test
    void editingAPurchaseNeedsAReason() {
        PurchaseHeaderEditDTO request = new PurchaseHeaderEditDTO();
        request.setSupplierId(2L);
        request.setReason(" ");

        assertThatThrownBy(() -> service.editHeader(5L, request))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("reason");

        verifyNoInteractions(purchaseRepository);
    }

    @Test
    void editingWithNothingToChangeIsRefused() {
        PurchaseHeaderEditDTO request = new PurchaseHeaderEditDTO();
        request.setReason("oops");

        assertThatThrownBy(() -> service.editHeader(5L, request))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Nothing to change");

        verifyNoInteractions(purchaseRepository);
    }

    @Test
    void aReversedPurchaseCannotBeEdited() {
        purchase.setStatus(DocumentStatus.REVERSED);
        when(purchaseRepository.findById(5L)).thenReturn(Optional.of(purchase));

        PurchaseHeaderEditDTO request = new PurchaseHeaderEditDTO();
        request.setSupplierId(2L);
        request.setReason("late fix");

        assertThatThrownBy(() -> service.editHeader(5L, request))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("posted");

        verifyNoInteractions(supplierRepository, productBatchRepository, auditService);
    }

    @Test
    void correctingAnExpiryUpdatesTheLineAndItsBatch() {
        LocalDateTime newExpiry = LocalDateTime.of(2027, 6, 1, 0, 0);
        when(purchaseRepository.findById(5L)).thenReturn(Optional.of(purchase));
        when(purchaseItemRepository.findById(50L)).thenReturn(Optional.of(item));
        when(productBatchRepository.findByPurchaseItemId(50L)).thenReturn(List.of(batch));

        service.correctExpiry(5L, 50L, newExpiry, "typed the wrong month");

        assertThat(item.getExpiryDate()).isEqualTo(newExpiry);
        assertThat(batch.getExpiryDate()).isEqualTo(newExpiry);
        verify(productBatchRepository).save(batch);
        verify(auditService).record(eq(AuditAction.PURCHASE_EXPIRY_CORRECTED), eq("Purchase"), eq(5L),
                eq("typed the wrong month"), contains("Panadol 500mg"));
    }

    @Test
    void aLineFromAnotherPurchaseIsRefused() {
        Purchase other = new Purchase();
        other.setId(9L);
        item.setPurchase(other);
        when(purchaseRepository.findById(5L)).thenReturn(Optional.of(purchase));
        when(purchaseItemRepository.findById(50L)).thenReturn(Optional.of(item));

        assertThatThrownBy(() -> service.correctExpiry(5L, 50L, LocalDateTime.of(2027, 6, 1, 0, 0), "fix"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("does not belong");

        verifyNoInteractions(productBatchRepository, auditService);
    }

    @Test
    void correctingAnExpiryNeedsADate() {
        assertThatThrownBy(() -> service.correctExpiry(5L, 50L, null, "fix"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("expiry date");

        verifyNoInteractions(purchaseRepository);
    }
}