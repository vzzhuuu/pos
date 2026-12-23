package com.vince.pos.purchasing;

import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.catalog.ProductUnitRepository;
import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.inventory.InventoryMovementRepository;
import com.vince.pos.inventory.ProductBatchRepository;
import com.vince.pos.partners.Supplier;
import com.vince.pos.partners.SupplierRepository;
import com.vince.pos.salesrules.PendingCostService;
import com.vince.pos.salesrules.SaleCostCorrectionService;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchaseInvoiceNumberTest {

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

    private PurchaseRequestDTO request(Supplier supplier, String invoiceNumber) {
        Purchase header = new Purchase();
        header.setSupplier(supplier);
        header.setSupplierInvoiceNumber(invoiceNumber);
        PurchaseRequestDTO dto = new PurchaseRequestDTO();
        dto.setPurchase(header);
        dto.setItems(List.of());
        return dto;
    }

    private Supplier supplier() {
        return new Supplier(3L, "Fresh Wholesale", "03 5550 1111", "4 Dock Rd");
    }

    @Test
    void theSameInvoiceFromTheSameSupplierIsRefusedAndNothingIsSaved() {
        when(purchaseRepository.existsBySupplierIdAndSupplierInvoiceNumberIgnoreCaseAndStatusNot(
                3L, "SI-100", DocumentStatus.REVERSED)).thenReturn(true);

        assertThatThrownBy(() -> service.createWithItems(request(supplier(), "SI-100")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("SI-100");
        verify(purchaseRepository, never()).save(any());
    }

    @Test
    void theNumberIsTrimmedBeforeItIsChecked() {
        when(purchaseRepository.existsBySupplierIdAndSupplierInvoiceNumberIgnoreCaseAndStatusNot(
                3L, "SI-100", DocumentStatus.REVERSED)).thenReturn(true);

        assertThatThrownBy(() -> service.createWithItems(request(supplier(), "  SI-100 ")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("already has a purchase");
    }

    @Test
    void anInvoiceNumberNeedsASupplier() {
        assertThatThrownBy(() -> service.createWithItems(request(null, "SI-100")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Pick a supplier");
    }

    @Test
    void anInvoiceNumberThatIsTooLongIsRefused() {
        assertThatThrownBy(() -> service.createWithItems(request(supplier(), "X".repeat(51))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("too long");
    }
}