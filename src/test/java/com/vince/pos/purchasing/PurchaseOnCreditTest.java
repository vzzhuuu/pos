package com.vince.pos.purchasing;

import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.catalog.ProductUnitRepository;
import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.identity.User;
import com.vince.pos.inventory.InventoryMovementRepository;
import com.vince.pos.inventory.ProductBatchRepository;
import com.vince.pos.partners.Supplier;
import com.vince.pos.payments.PaymentTerm;
import com.vince.pos.salesrules.PendingCostService;
import com.vince.pos.shared.exception.ValidationException;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchaseOnCreditTest {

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

    @InjectMocks private PurchaseService service;

    @Test
    void aPurchaseOnCreditAnnouncesItsTermSupplierAndTotal() {
        allowPosting();
        Purchase header = new Purchase();
        header.setSupplier(supplier());
        header.setPaymentTerm(PaymentTerm.MONTHLY);

        service.createWithItems(new PurchaseRequestDTO(header, List.of(item("20.00", 3))));

        ArgumentCaptor<PurchasePosted> captor = ArgumentCaptor.forClass(PurchasePosted.class);
        verify(events).publishEvent(captor.capture());
        assertThat(captor.getValue().paymentTerm()).isEqualTo(PaymentTerm.MONTHLY);
        assertThat(captor.getValue().supplierId()).isEqualTo(9L);
        assertThat(captor.getValue().total()).isEqualByComparingTo("60.00");
    }

    @Test
    void aPurchaseWithNoTermIsPaidAtDelivery() {
        allowPosting();
        Purchase header = new Purchase();
        header.setPaymentTerm(null);   // the browser sent no term

        service.createWithItems(new PurchaseRequestDTO(header, List.of(item("10.00", 1))));

        assertThat(header.getPaymentTerm()).isEqualTo(PaymentTerm.COD);
        ArgumentCaptor<PurchasePosted> captor = ArgumentCaptor.forClass(PurchasePosted.class);
        verify(events).publishEvent(captor.capture());
        assertThat(captor.getValue().paymentTerm()).isEqualTo(PaymentTerm.COD);
    }

    @Test
    void aPurchaseToPayLaterNeedsASupplier() {
        Purchase header = new Purchase();
        header.setPaymentTerm(PaymentTerm.WEEKLY);

        assertThatThrownBy(() -> service.createWithItems(new PurchaseRequestDTO(header, List.of(item("10.00", 1)))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("supplier");

        verify(purchaseRepository, never()).save(any(Purchase.class));
    }

    private void allowPosting() {
        Product product = new Product();
        product.setId(1L);
        product.setStock(0);
        when(purchaseRepository.save(any(Purchase.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(currentUserService.require()).thenReturn(new User());
    }

    private Supplier supplier() {
        Supplier supplier = new Supplier();
        supplier.setId(9L);
        return supplier;
    }

    private PurchaseItem item(String price, int quantity) {
        Product product = new Product();
        product.setId(1L);
        PurchaseItem item = new PurchaseItem();
        item.setProduct(product);
        item.setQuantity(quantity);
        item.setBuyPrice(new BigDecimal(price));
        return item;
    }
}