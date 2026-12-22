package com.vince.pos.purchasing;

import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.catalog.ProductUnitRepository;
import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.identity.User;
import com.vince.pos.inventory.InventoryMovementRepository;
import com.vince.pos.inventory.ProductBatchRepository;
import com.vince.pos.salesrules.PendingCostService;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PurchaseDateAndTotalsTest {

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

    private PurchaseRequestDTO request(LocalDateTime date, String base, String discount, String type,
                                       String sentBuyPrice, int qty, String tax) {
        Product productRef = new Product();
        productRef.setId(5L);
        PurchaseItem item = new PurchaseItem();
        item.setProduct(productRef);
        item.setQuantity(qty);
        if (base != null) item.setBasePrice(new BigDecimal(base));
        if (discount != null) item.setSupplierDiscount(new BigDecimal(discount));
        item.setDiscountType(type);
        item.setBuyPrice(new BigDecimal(sentBuyPrice));
        item.setTax(new BigDecimal(tax));
        Purchase purchase = new Purchase();
        purchase.setDate(date);
        purchase.setTotalAmount(new BigDecimal("999.00"));   // a wrong total from the browser
        PurchaseRequestDTO dto = new PurchaseRequestDTO();
        dto.setPurchase(purchase);
        dto.setItems(List.of(item));
        return dto;
    }

    private void givenEverythingElseWorks() {
        when(currentUserService.require()).thenReturn(new User());
        Product product = new Product();
        product.setId(5L);
        product.setStock(0);
        when(productRepository.findById(5L)).thenReturn(Optional.of(product));
        when(purchaseRepository.save(any(Purchase.class))).thenAnswer(i -> {
            Purchase saved = i.getArgument(0);
            saved.setId(10L);
            return saved;
        });
    }

    @Test
    void aPurchaseCannotBeDatedInTheFuture() {
        PurchaseRequestDTO dto = request(LocalDateTime.now().plusDays(1), null, null, null, "2.00", 1, "0");
        assertThatThrownBy(() -> service.createWithItems(dto))
                .isInstanceOf(ValidationException.class).hasMessageContaining("future");
    }

    @Test
    void aPurchaseOlderThanTheLimitIsRefused() {
        PurchaseRequestDTO dto = request(LocalDateTime.now().minusDays(31), null, null, null, "2.00", 1, "0");
        assertThatThrownBy(() -> service.createWithItems(dto))
                .isInstanceOf(ValidationException.class).hasMessageContaining("30 days");
    }

    @Test
    void aPurchaseExactlyAtTheLimitIsAllowed() {
        givenEverythingElseWorks();
        LocalDateTime date = LocalDateTime.now().minusDays(30).withHour(12).withMinute(0);
        Purchase saved = service.createWithItems(request(date, null, null, null, "2.00", 1, "0"));
        assertThat(saved.getDate()).isEqualTo(date);
    }

    @Test
    void aPurchaseWithNoDateIsDatedNow() {
        givenEverythingElseWorks();
        Purchase saved = service.createWithItems(request(null, null, null, null, "2.00", 1, "0"));
        assertThat(saved.getDate()).isAfter(LocalDateTime.now().minusMinutes(1));
    }

    @Test
    void aPercentDiscountIsWorkedOutByTheServerNotTrustedFromTheBrowser() {
        givenEverythingElseWorks();
        // 3 x (10.00 less 10%) + 1.00 tax = 28.00, whatever the browser claimed
        PurchaseRequestDTO dto = request(null, "10.00", "10", "percent", "1.00", 3, "1.00");
        Purchase saved = service.createWithItems(dto);
        PurchaseItem item = dto.getItems().get(0);
        assertThat(item.getBuyPrice()).isEqualByComparingTo("9.00");
        assertThat(item.getSubtotal()).isEqualByComparingTo("28.00");
        assertThat(saved.getTotalAmount()).isEqualByComparingTo("28.00");
    }

    @Test
    void aFixedAmountDiscountComesOffThePricePerUnit() {
        givenEverythingElseWorks();
        PurchaseRequestDTO dto = request(null, "10.00", "2.50", "amount", "10.00", 4, "0");
        Purchase saved = service.createWithItems(dto);
        assertThat(dto.getItems().get(0).getBuyPrice()).isEqualByComparingTo("7.50");
        assertThat(saved.getTotalAmount()).isEqualByComparingTo("30.00");
    }

    @Test
    void withNoBasePriceTheSentPriceIsFinalAndTheSubtotalIsStillRecalculated() {
        givenEverythingElseWorks();
        PurchaseRequestDTO dto = request(null, null, null, null, "2.00", 10, "0");
        dto.getItems().get(0).setSubtotal(new BigDecimal("5.00"));   // wrong subtotal from the browser
        Purchase saved = service.createWithItems(dto);
        assertThat(dto.getItems().get(0).getSubtotal()).isEqualByComparingTo("20.00");
        assertThat(saved.getTotalAmount()).isEqualByComparingTo("20.00");
    }

    @Test
    void theSamePurchaseKeySentTwiceDoesNotPostASecondPurchase() {
        Purchase already = new Purchase();
        already.setId(55L);
        when(purchaseRepository.findByIdempotencyKey("key-1")).thenReturn(Optional.of(already));
        PurchaseRequestDTO dto = request(null, null, null, null, "2.00", 1, "0");
        dto.getPurchase().setIdempotencyKey("key-1");

        Purchase result = service.createWithItems(dto);

        assertThat(result).isSameAs(already);
        verify(purchaseRepository, never()).save(any(Purchase.class));
    }

    @Test
    void aNewPurchaseKeyIsStoredWithThePurchase() {
        givenEverythingElseWorks();
        PurchaseRequestDTO dto = request(null, null, null, null, "2.00", 1, "0");
        dto.getPurchase().setIdempotencyKey("  key-2  ");

        Purchase saved = service.createWithItems(dto);

        assertThat(saved.getIdempotencyKey()).isEqualTo("key-2");
    }
}