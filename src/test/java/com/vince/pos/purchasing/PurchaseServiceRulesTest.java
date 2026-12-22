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
import com.vince.pos.inventory.ProductBatchRepository;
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
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PurchaseServiceRulesTest {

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


    private PurchaseRequestDTO givenARequestWithOneItem() {
        Product productRef = new Product();
        productRef.setId(5L);
        PurchaseItem item = new PurchaseItem();
        item.setProduct(productRef);
        item.setQuantity(10);
        item.setBuyPrice(new BigDecimal("2.00"));
        item.setTax(BigDecimal.ZERO);

        Purchase purchase = new Purchase();
        purchase.setTotalAmount(new BigDecimal("20.00"));

        PurchaseRequestDTO request = new PurchaseRequestDTO();
        request.setPurchase(purchase);
        request.setItems(List.of(item));
        return request;
    }

    private User givenJaneIsLoggedIn() {
        User jane = new User();
        jane.setUsername("jane");
        when(currentUserService.require()).thenReturn(jane);
        return jane;
    }

    private void givenTheProductExists() {
        Product product = new Product();
        product.setId(5L);
        product.setStock(0);
        when(productRepository.findById(5L)).thenReturn(Optional.of(product));
    }

    private void givenSavingAPurchaseAssignsAnId() {
        when(purchaseRepository.save(any(Purchase.class))).thenAnswer(i -> {
            Purchase saved = i.getArgument(0);
            saved.setId(10L);
            return saved;
        });
    }

    @Test
    void thePurchaseIsRecordedAsMadeByTheLoggedInUserNotWhoeverTheBrowserNamed() {
        PurchaseRequestDTO request = givenARequestWithOneItem();
        User mallory = new User();
        mallory.setUsername("mallory");
        request.getPurchase().setUser(mallory);
        User jane = givenJaneIsLoggedIn();
        givenTheProductExists();
        givenSavingAPurchaseAssignsAnId();

        Purchase saved = service.createWithItems(request);

        assertThat(saved.getUser()).isSameAs(jane);
        ArgumentCaptor<InventoryMovement> movement = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(inventoryMovementRepository).save(movement.capture());
        assertThat(movement.getValue().getUser()).isSameAs(jane);
    }

    @Test
    void idsSentByTheBrowserCannotOverwriteExistingRows() {
        PurchaseRequestDTO request = givenARequestWithOneItem();
        request.getPurchase().setId(99L);
        request.getItems().get(0).setId(88L);
        Long[] purchaseIdWhenSaved = new Long[1];
        Long[] itemIdWhenSaved = new Long[1];
        when(purchaseRepository.save(any(Purchase.class))).thenAnswer(i -> {
            Purchase saved = i.getArgument(0);
            purchaseIdWhenSaved[0] = saved.getId();
            saved.setId(10L);
            return saved;
        });
        when(purchaseItemRepository.save(any(PurchaseItem.class))).thenAnswer(i -> {
            PurchaseItem saved = i.getArgument(0);
            itemIdWhenSaved[0] = saved.getId();
            return saved;
        });
        givenJaneIsLoggedIn();
        givenTheProductExists();

        service.createWithItems(request);

        assertThat(purchaseIdWhenSaved[0]).isNull();
        assertThat(itemIdWhenSaved[0]).isNull();
    }

    @Test
    void aPurchaseWithNoItemsIsRefusedAndNothingIsSaved() {
        PurchaseRequestDTO request = givenARequestWithOneItem();
        request.setItems(List.of());

        assertThatThrownBy(() -> service.createWithItems(request))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("at least one item");
        verifyNoInteractions(purchaseRepository, currentUserService, auditService);
    }

    @Test
    void anItemWithoutAProductIsRefusedAndNothingIsSaved() {
        PurchaseRequestDTO request = givenARequestWithOneItem();
        request.getItems().get(0).setProduct(null);

        assertThatThrownBy(() -> service.createWithItems(request))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("needs a product");
        verifyNoInteractions(purchaseRepository, auditService);
    }

    @Test
    void recordingAPurchaseIsAudited() {
        PurchaseRequestDTO request = givenARequestWithOneItem();
        givenJaneIsLoggedIn();
        givenTheProductExists();
        givenSavingAPurchaseAssignsAnId();

        service.createWithItems(request);

        verify(auditService).record(eq(AuditAction.PURCHASE_CREATED), eq("Purchase"), eq(10L),
                isNull(), contains("1 item(s)"));
    }
}