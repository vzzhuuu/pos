package com.vince.pos.sales;

import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.catalog.ProductUnit;
import com.vince.pos.catalog.ProductUnitRepository;
import com.vince.pos.security.ApprovalDTO;
import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.inventory.InventoryMovementRepository;
import com.vince.pos.inventory.ProductBatch;
import com.vince.pos.inventory.ProductBatchRepository;
import com.vince.pos.partners.Customer;
import com.vince.pos.partners.CustomerRepository;
import com.vince.pos.payments.debts.DebtRepository;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.salesrules.NegativeStockOverrideService;
import com.vince.pos.salesrules.PriceOverrideService;
import com.vince.pos.settings.Settings;
import com.vince.pos.settings.SettingsRepository;
import com.vince.pos.shared.DocumentNumberService;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaleServiceTest {

    @Mock private SaleRepository saleRepository;
    @Mock private SaleItemRepository saleItemRepository;
    @Mock private SaleAdjustmentRepository saleAdjustmentRepository;
    @Mock private ProductRepository productRepository;
    @Mock private ProductBatchRepository productBatchRepository;
    @Mock private ProductUnitRepository productUnitRepository;
    @Mock private DebtRepository debtRepository;
    @Mock private SaleItemAllocationRepository saleItemAllocationRepository;
    @Mock private InventoryMovementRepository inventoryMovementRepository;
    @Mock private AuditService auditService;
    @Mock private DocumentNumberService documentNumberService;
    @Mock private CustomerRepository customerRepository;
    @Mock private SettingsRepository settingsRepository;
    @Mock
    PriceOverrideService priceOverrideService;
    @Mock
    NegativeStockOverrideService negativeStockOverrideService;
    @Mock CurrentUserService currentUserService;

    @InjectMocks private SaleService saleService;

    private Product product;

    @BeforeEach
    void setUp() {
        product = new Product();
        product.setId(1L);
        product.setName("Coca Cola 1.25L");
        product.setStock(100);
    }

    private ProductBatch batch(long id, int remaining, String cost) {
        ProductBatch b = new ProductBatch();
        b.setId(id);
        b.setProduct(product);
        b.setQuantity(remaining);
        b.setQuantityRemaining(remaining);
        b.setBuyPrice(new BigDecimal(cost));
        return b;
    }

    private SaleRequestDTO requestFor(int quantity) {
        Sale sale = new Sale();
        sale.setPaymentStatus(PaymentStatus.SETTLED);   // skips the debt logic

        SaleItem item = new SaleItem();
        item.setProduct(product);
        item.setQuantity(quantity);
        item.setUnitPrice(new BigDecimal("4.00"));

        return new SaleRequestDTO(sale, List.of(item));
    }

    private void stubSaleAndProduct() {
        when(saleRepository.save(any(Sale.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
    }

    @Test
    void sellsFromTheEarliestExpiringBatchFirstAndRecordsCost() {
        stubSaleAndProduct();
        ProductBatch soon = batch(1, 5, "2.00");
        ProductBatch later = batch(2, 10, "3.00");
        when(productBatchRepository.findSellableBatchesFefo(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(soon, later));

        SaleRequestDTO request = requestFor(8);
        saleService.createWithItems(request);

        assertThat(soon.getQuantityRemaining()).isEqualTo(0);
        assertThat(later.getQuantityRemaining()).isEqualTo(7);
        assertThat(product.getStock()).isEqualTo(92);

        ArgumentCaptor<SaleItemAllocation> captor = ArgumentCaptor.forClass(SaleItemAllocation.class);
        verify(saleItemAllocationRepository, times(2)).save(captor.capture());
        List<SaleItemAllocation> allocations = captor.getAllValues();
        assertThat(allocations).extracting(SaleItemAllocation::getQuantity).containsExactly(5, 3);
        assertThat(allocations).extracting(a -> a.getBatch().getId()).containsExactly(1L, 2L);

        // 5 x 2.00 + 3 x 3.00
        assertThat(request.getItems().get(0).getCost()).isEqualByComparingTo("19.00");
    }

    @Test
    void rejectsASaleWhenThereIsNotEnoughSellableStock() {
        stubSaleAndProduct();
        when(productBatchRepository.findSellableBatchesFefo(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(batch(1, 5, "2.00")));

        assertThatThrownBy(() -> saleService.createWithItems(requestFor(8)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Not enough stock");

        verify(productBatchRepository, never()).save(any());
        verify(saleItemAllocationRepository, never()).save(any());
        assertThat(product.getStock()).isEqualTo(100);
    }

    @Test
    void sellingByTheCartonDeductsBaseUnits() {
        stubSaleAndProduct();
        ProductUnit carton = new ProductUnit();
        carton.setId(7L);
        carton.setConversionFactor(12);
        when(productUnitRepository.findById(7L)).thenReturn(Optional.of(carton));

        ProductBatch b = batch(1, 100, "1.00");
        when(productBatchRepository.findSellableBatchesFefo(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(b));

        SaleRequestDTO request = requestFor(2);              // 2 cartons
        ProductUnit reference = new ProductUnit();           // the browser only sends the id
        reference.setId(7L);
        request.getItems().get(0).setProductUnit(reference);

        saleService.createWithItems(request);

        assertThat(b.getQuantityRemaining()).isEqualTo(76);  // 24 bottles taken
        assertThat(product.getStock()).isEqualTo(76);
        assertThat(request.getItems().get(0).getCost()).isEqualByComparingTo("24.00");
    }

    @Test
    void anOverriddenSaleIsAuditedWithItsApproval() {
        stubSaleAndProduct();
        ProductUnit carton = new ProductUnit();
        carton.setId(7L);
        carton.setConversionFactor(12);
        when(productUnitRepository.findById(7L)).thenReturn(Optional.of(carton));

        ProductBatch b = batch(1, 100, "1.00");
        when(productBatchRepository.findSellableBatchesFefo(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(b));

        SaleRequestDTO request = requestFor(2);              // 2 cartons
        ApprovalDTO approval = new ApprovalDTO();
               request.setApproval(approval);
               when(priceOverrideService.authorise(any(), any(), any(), eq(approval)))
                       .thenReturn(List.of("Panadol 500mg: list price 4.50, charged 4.00"));
        ProductUnit reference = new ProductUnit();           // the browser only sends the id
        reference.setId(7L);
        request.getItems().get(0).setProductUnit(reference);

        saleService.createWithItems(request);

        verify(priceOverrideService).record(any(),
                eq(List.of("Panadol 500mg: list price 4.50, charged 4.00")));
    }

    @Test
    void theSaleLineIsStampedWithTheUnitsFactorAndTheBrowserCannotChooseIt() {
        stubSaleAndProduct();
        ProductUnit carton = new ProductUnit();
        carton.setId(7L);
        carton.setConversionFactor(12);
        when(productUnitRepository.findById(7L)).thenReturn(Optional.of(carton));

        ProductBatch b = batch(1, 100, "1.00");
        when(productBatchRepository.findSellableBatchesFefo(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(b));

        SaleRequestDTO request = requestFor(2);              // 2 cartons
        request.getItems().get(0).setConversionFactor(999);   // the browser tries to choose the factor
        ProductUnit reference = new ProductUnit();           // the browser only sends the id
        reference.setId(7L);
        request.getItems().get(0).setProductUnit(reference);

        saleService.createWithItems(request);

        assertThat(b.getQuantityRemaining()).isEqualTo(76);  // 24 bottles taken
        assertThat(product.getStock()).isEqualTo(76);
        assertThat(request.getItems().get(0).getCost()).isEqualByComparingTo("24.00");
        assertThat(request.getItems().get(0).getConversionFactor()).isEqualTo(12);   // the server stamped the unit's real factor
    }

    @Test
    void returnOfZeroOrLessIsRejected() {
        SaleItem sold = new SaleItem();
        sold.setId(10L);
        sold.setQuantity(3);
        when(saleItemRepository.findById(10L)).thenReturn(Optional.of(sold));

        assertThatThrownBy(() -> saleService.processReturn(new ReturnRequestDTO(1L, 10L, 0, "changed mind")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("greater than 0");
    }

    @Test
    void cannotReturnMoreThanWasSold() {
        SaleItem sold = new SaleItem();
        sold.setId(10L);
        sold.setQuantity(3);
        when(saleItemRepository.findById(10L)).thenReturn(Optional.of(sold));

        assertThatThrownBy(() -> saleService.processReturn(new ReturnRequestDTO(1L, 10L, 4, "faulty")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("more than was sold");
    }

    @Test
    void newSalesAreAlwaysPostedWithTheNextNumberWhateverTheBrowserSent() {
        stubSaleAndProduct();
        when(documentNumberService.nextSaleCode(any(LocalDateTime.class))).thenReturn("20261121-0001");
        when(productBatchRepository.findSellableBatchesFefo(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(batch(1, 10, "2.00")));

        SaleRequestDTO request = requestFor(1);
        request.getSale().setStatus(DocumentStatus.REVERSED);   // a cheating browser
        request.getSale().setReversalOfId(99L);

        Sale saved = saleService.createWithItems(request);

        assertThat(saved.getSaleCode()).isEqualTo("20261121-0001");
        assertThat(saved.getStatus()).isEqualTo(DocumentStatus.POSTED);
        assertThat(saved.getReversalOfId()).isNull();
    }

    @Test
    void totalsAreWorkedOutFromTheLinesNotTakenFromTheBrowser() {
        stubSaleAndProduct();
        Settings settings = new Settings();
        settings.setTaxPercentage(new BigDecimal("10"));
        when(settingsRepository.findAll()).thenReturn(List.of(settings));
        when(productBatchRepository.findSellableBatchesFefo(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(batch(1, 10, "2.00")));

        SaleRequestDTO request = requestFor(2);                         // 2 x 4.00 = 8.00
        request.getItems().get(0).setDiscount(new BigDecimal("1.00"));
        request.setOverallDiscount(new BigDecimal("0.50"));
        Sale sale = request.getSale();
        sale.setTotal(new BigDecimal("999.00"));                        // a cheating browser
        sale.setFinalAmount(new BigDecimal("1.00"));
        sale.setTax(BigDecimal.ZERO);

        saleService.createWithItems(request);

        assertThat(sale.getTotal()).isEqualByComparingTo("8.00");
        assertThat(sale.getDiscount()).isEqualByComparingTo("1.50");    // 1.00 line + 0.50 overall
        assertThat(sale.getTax()).isEqualByComparingTo("0.65");         // 10% of 6.50
        assertThat(sale.getFinalAmount()).isEqualByComparingTo("7.15");
        assertThat(request.getItems().get(0).getSubtotal()).isEqualByComparingTo("7.00");
    }

    @Test
    void anOverallDiscountBiggerThanTheSaleIsRejected() {
        SaleRequestDTO request = requestFor(2);                         // 8.00
        request.setOverallDiscount(new BigDecimal("9.00"));

        assertThatThrownBy(() -> saleService.createWithItems(request))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Overall discount");

        verify(saleRepository, never()).save(any());
    }

    @Test
    void aLineWithZeroQuantityIsRejected() {
        assertThatThrownBy(() -> saleService.createWithItems(requestFor(0)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("greater than 0");
    }

    @Test
    void aSaleWithNoItemsIsRejected() {
        assertThatThrownBy(() -> saleService.createWithItems(new SaleRequestDTO(new Sale(), List.of())))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("at least one item");
    }

    @Test
    void theCustomerDiscountComesFromTheCustomerRecordNotTheBrowser() {
        stubSaleAndProduct();
        Customer customer = new Customer();
        customer.setId(5L);
        customer.setDiscountPercentage(new BigDecimal("10"));
        when(customerRepository.findById(5L)).thenReturn(Optional.of(customer));
        when(productBatchRepository.findSellableBatchesFefo(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(batch(1, 10, "2.00")));

        SaleRequestDTO request = requestFor(2);                         // 2 x 4.00 = 8.00
        request.getItems().get(0).setDiscount(new BigDecimal("1.00"));
        Customer reference = new Customer();                            // the browser only sends the id
        reference.setId(5L);
        request.getSale().setCustomer(reference);
        request.getSale().setDiscount(BigDecimal.ZERO);                 // and claims no discount at all

        saleService.createWithItems(request);

        // (8.00 - 1.00 line discount) x 10% = 0.70, so 1.70 off in total
        assertThat(request.getSale().getDiscount()).isEqualByComparingTo("1.70");
        assertThat(request.getSale().getFinalAmount()).isEqualByComparingTo("6.30");
    }

    @Test
    void aRefusedOverrideSavesNothing() {
        SaleRequestDTO request = requestFor(1);
        when(priceOverrideService.authorise(any(), any(), any(), any()))
                .thenThrow(new AccessDeniedException("This action needs a manager's approval"));

        assertThatThrownBy(() -> saleService.createWithItems(request))
                .isInstanceOf(AccessDeniedException.class);

        verify(saleRepository, never()).save(any());
    }

    @Test
    void theSameSaleKeySentTwiceDoesNotPostASecondSale() {
        Sale already = new Sale();
        already.setId(77L);
        when(saleRepository.findByIdempotencyKey("key-1")).thenReturn(Optional.of(already));
        SaleRequestDTO request = requestFor(1);
        request.getSale().setIdempotencyKey("key-1");

        Sale result = saleService.createWithItems(request);

        assertThat(result).isSameAs(already);
        verify(saleRepository, never()).save(any(Sale.class));
    }

    @Test
    void aTooLongRequestKeyIsRefused() {
        SaleRequestDTO request = requestFor(1);
        request.getSale().setIdempotencyKey("x".repeat(65));
        assertThatThrownBy(() -> saleService.createWithItems(request))
                .isInstanceOf(ValidationException.class);
    }
}