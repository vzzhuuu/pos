package com.vince.pos.sales;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.catalog.ProductUnit;
import com.vince.pos.catalog.ProductUnitRepository;
import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.inventory.InventoryMovement;
import com.vince.pos.inventory.InventoryMovementRepository;
import com.vince.pos.inventory.MovementType;
import com.vince.pos.inventory.ProductBatch;
import com.vince.pos.inventory.ProductBatchRepository;
import com.vince.pos.payments.*;
import com.vince.pos.payments.debts.Debt;
import com.vince.pos.payments.debts.DebtRepository;
import com.vince.pos.payments.receipts.PaymentService;
import com.vince.pos.security.ApprovalDTO;
import com.vince.pos.partners.Customer;
import com.vince.pos.partners.CustomerRepository;
import com.vince.pos.salesrules.NegativeStockOverrideService;
import com.vince.pos.salesrules.PriceOverrideService;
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
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SaleServiceAdjustmentsTest {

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
    @Mock PriceOverrideService priceOverrideService;
    @Mock NegativeStockOverrideService negativeStockOverrideService;
    @Mock CurrentUserService currentUserService;
    @Mock
    PaymentService paymentService;

    @InjectMocks private SaleService saleService;

    private final LocalDateTime now = LocalDateTime.now();
    private Product product;
    private Sale sale;

    @BeforeEach
    void setUp() {
        product = new Product();
        product.setId(1L);
        product.setName("Coca Cola 1.25L");
        product.setStock(90);
        lenient().when(productRepository.findById(1L)).thenReturn(Optional.of(product));

        sale = new Sale();
        sale.setId(100L);
        sale.setDiscount(BigDecimal.ZERO);
        sale.setTax(BigDecimal.ZERO);
        sale.setPaymentStatus(PaymentStatus.SETTLED);
        sale.setSaleCode("20261121-0001");
    }

    // ---------- helpers ----------

    private ProductBatch batch(long id, int remaining, String cost, LocalDateTime expiry) {
        ProductBatch b = new ProductBatch();
        b.setId(id);
        b.setProduct(product);
        b.setQuantity(100);
        b.setQuantityRemaining(remaining);
        b.setBuyPrice(new BigDecimal(cost));
        b.setExpiryDate(expiry);
        return b;
    }

    private SaleItem soldLine(long id, int qty, String unitPrice, String cost) {
        SaleItem line = new SaleItem();
        line.setId(id);
        line.setSale(sale);
        line.setProduct(product);
        line.setQuantity(qty);
        line.setUnitPrice(new BigDecimal(unitPrice));
        line.setDiscount(BigDecimal.ZERO);
        line.setSubtotal(new BigDecimal(unitPrice).multiply(BigDecimal.valueOf(qty)));
        line.setCost(new BigDecimal(cost));
        return line;
    }

    private SaleItemAllocation allocation(long id, SaleItem line, ProductBatch batch, int qty, String unitCost) {
        SaleItemAllocation a = new SaleItemAllocation();
        a.setId(id);
        a.setSaleItem(line);
        a.setBatch(batch);
        a.setQuantity(qty);
        a.setUnitCost(new BigDecimal(unitCost));
        return a;
    }

    private void givenAllocations(SaleItem line, SaleItemAllocation... newestFirst) {
        when(saleItemAllocationRepository.findBySaleItemIdOrderByIdDesc(line.getId()))
                .thenReturn(List.of(newestFirst));
    }

    private Sale updatedSale(String discount, String tax, String total) {
        Sale s = new Sale();
        s.setTotal(new BigDecimal(total));
        s.setDiscount(new BigDecimal(discount));
        s.setTax(new BigDecimal(tax));
        s.setPaymentStatus(PaymentStatus.SETTLED);
        return s;
    }

    // ---------- returns ----------

    @Test
    void returnPutsStockBackIntoTheLastPickedBatchAndShrinksTheSale() {
        ProductBatch a = batch(1, 7, "2.00", now.plusDays(30));    // 3 were taken from here
        ProductBatch b = batch(2, 8, "3.00", now.plusDays(60));    // then 2 from here
        SaleItem line = soldLine(10, 5, "4.00", "12.00");          // 3x2.00 + 2x3.00
        when(saleItemRepository.findById(10L)).thenReturn(Optional.of(line));
        givenAllocations(line, allocation(2, line, b, 2, "3.00"), allocation(1, line, a, 3, "2.00"));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of(line));

        saleService.processReturn(new ReturnRequestDTO(100L, 10L, 2, "faulty"));

        assertThat(b.getQuantityRemaining()).isEqualTo(10);
        assertThat(a.getQuantityRemaining()).isEqualTo(7);
        assertThat(product.getStock()).isEqualTo(92);
        assertThat(line.getQuantity()).isEqualTo(3);
        assertThat(line.getSubtotal()).isEqualByComparingTo("12.00");
        assertThat(line.getCost()).isEqualByComparingTo("6.00");          // the returned 2 x 3.00 leave the cost
        assertThat(sale.getTotal()).isEqualByComparingTo("12.00");
        assertThat(sale.getFinalAmount()).isEqualByComparingTo("12.00");

        ArgumentCaptor<InventoryMovement> movement = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(inventoryMovementRepository).save(movement.capture());
        assertThat(movement.getValue().getMovementType()).isEqualTo(MovementType.RETURN);
        assertThat(movement.getValue().getQuantityChange()).isEqualTo(2);

        ArgumentCaptor<SaleAdjustment> adjustment = ArgumentCaptor.forClass(SaleAdjustment.class);
        verify(saleAdjustmentRepository).save(adjustment.capture());
        assertThat(adjustment.getValue().getReason()).contains("Return").contains("faulty");

        verify(auditService).record(eq(AuditAction.SALE_RETURNED), eq("Sale"), eq(100L),
                eq("faulty"), anyString());
    }

    @Test
    void returnFromAnExpiredBatchRefundsButDoesNotRestockOrRemoveTheCost() {
        ProductBatch expired = batch(1, 0, "2.00", now.minusDays(1));
        SaleItem line = soldLine(10, 2, "4.00", "4.00");
        when(saleItemRepository.findById(10L)).thenReturn(Optional.of(line));
        givenAllocations(line, allocation(1, line, expired, 2, "2.00"));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of(line));

        saleService.processReturn(new ReturnRequestDTO(100L, 10L, 2, "customer changed mind"));

        assertThat(expired.getQuantityRemaining()).isEqualTo(0);
        assertThat(product.getStock()).isEqualTo(90);
        verify(productBatchRepository, never()).save(any());
        assertThat(line.getQuantity()).isEqualTo(0);
        assertThat(sale.getTotal()).isEqualByComparingTo("0.00");          // the customer is still refunded
        assertThat(line.getCost()).isEqualByComparingTo("4.00");           // the loss stays on the books

        ArgumentCaptor<SaleAdjustment> adjustment = ArgumentCaptor.forClass(SaleAdjustment.class);
        verify(saleAdjustmentRepository).save(adjustment.capture());
        assertThat(adjustment.getValue().getReason()).contains("Not restocked");
    }

    @Test
    void returningOneCartonRestoresTwelveBottles() {
        ProductUnit carton = new ProductUnit();
        carton.setId(7L);
        carton.setConversionFactor(12);

        ProductBatch b = batch(1, 76, "1.00", now.plusDays(30));
        SaleItem line = soldLine(10, 2, "30.00", "24.00");              // 2 cartons = 24 bottles
        line.setProductUnit(carton);
        line.setConversionFactor(12);
        when(saleItemRepository.findById(10L)).thenReturn(Optional.of(line));
        givenAllocations(line, allocation(1, line, b, 24, "1.00"));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of(line));

        saleService.processReturn(new ReturnRequestDTO(100L, 10L, 1, "damaged carton"));

        assertThat(b.getQuantityRemaining()).isEqualTo(88);
        assertThat(product.getStock()).isEqualTo(102);
        assertThat(line.getQuantity()).isEqualTo(1);
        assertThat(line.getSubtotal()).isEqualByComparingTo("30.00");
        assertThat(line.getCost()).isEqualByComparingTo("12.00");
    }

    @Test
    void aReturnUsesTheFactorSavedOnTheLineEvenIfTheUnitWasRedefinedLater() {
        ProductUnit carton = new ProductUnit();
        carton.setId(7L);
        carton.setConversionFactor(24);                              // redefined as 24 after the sale

        ProductBatch b = batch(1, 76, "1.00", now.plusDays(30));
        SaleItem line = soldLine(10, 2, "30.00", "24.00");           // sold as 2 cartons of 12 = 24 bottles
        line.setProductUnit(carton);
        line.setConversionFactor(12);
        when(saleItemRepository.findById(10L)).thenReturn(Optional.of(line));
        givenAllocations(line, allocation(1, line, b, 24, "1.00"));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of(line));

        saleService.processReturn(new ReturnRequestDTO(100L, 10L, 1, "damaged carton"));

        assertThat(b.getQuantityRemaining()).isEqualTo(88);          // 12 bottles back, not 24
        assertThat(product.getStock()).isEqualTo(102);
    }

    @Test
    void aReversalUsesTheFactorSavedOnTheLineEvenIfTheUnitWasRedefinedLater() {
        ProductUnit carton = new ProductUnit();
        carton.setId(7L);
        carton.setConversionFactor(6);                               // redefined as 6 after the sale

        ProductBatch b = batch(1, 76, "1.00", now.plusDays(30));
        SaleItem line = soldLine(10, 2, "30.00", "24.00");           // sold as 2 cartons of 12 = 24 bottles
        line.setProductUnit(carton);
        line.setConversionFactor(12);
        sale.setFinalAmount(new BigDecimal("60.00"));
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of(line));
        givenAllocations(line, allocation(1, line, b, 24, "1.00"));

        saleService.reverseSale(100L, "wrong customer");

        assertThat(b.getQuantityRemaining()).isEqualTo(100);         // all 24 bottles back, not 12
        assertThat(product.getStock()).isEqualTo(114);
    }

    @Test
    void returnShrinksLineDiscountCustomerDiscountAndTaxInProportion() {
        // 4 x 10.00 = 40.00, line discount 4.00, customer 10% of 36.00 = 3.60, tax 10% of 32.40 = 3.24
        ProductBatch b = batch(1, 6, "2.00", now.plusDays(30));
        SaleItem line = soldLine(10, 4, "10.00", "8.00");
        line.setDiscount(new BigDecimal("4.00"));
        line.setSubtotal(new BigDecimal("36.00"));
        sale.setTotal(new BigDecimal("40.00"));
        sale.setDiscount(new BigDecimal("7.60"));
        sale.setTax(new BigDecimal("3.24"));
        sale.setFinalAmount(new BigDecimal("35.64"));
        when(saleItemRepository.findById(10L)).thenReturn(Optional.of(line));
        givenAllocations(line, allocation(1, line, b, 4, "2.00"));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of(line));

        saleService.processReturn(new ReturnRequestDTO(100L, 10L, 1, "one too many"));

        // exactly what a fresh sale of 3 x 10.00 would cost: 30 - 3.00 line - 2.70 customer = 24.30, tax 2.43
        assertThat(line.getDiscount()).isEqualByComparingTo("3.00");
        assertThat(line.getSubtotal()).isEqualByComparingTo("27.00");
        assertThat(sale.getTotal()).isEqualByComparingTo("30.00");
        assertThat(sale.getDiscount()).isEqualByComparingTo("5.70");
        assertThat(sale.getTax()).isEqualByComparingTo("2.43");
        assertThat(sale.getFinalAmount()).isEqualByComparingTo("26.73");
    }

    // ---------- reversal ----------

    @Test
    void reversingPutsEveryUnitBackAndKeepsTheRecord() {
        ProductBatch a = batch(1, 7, "2.00", now.plusDays(30));
        ProductBatch b = batch(2, 8, "3.00", now.plusDays(60));
        SaleItem line = soldLine(10, 5, "4.00", "12.00");
        sale.setFinalAmount(new BigDecimal("20.00"));
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of(line));
        givenAllocations(line, allocation(2, line, b, 2, "3.00"), allocation(1, line, a, 3, "2.00"));

        Map<String, Object> result = saleService.reverseSale(100L, "wrong customer");

        assertThat(a.getQuantityRemaining()).isEqualTo(10);
        assertThat(b.getQuantityRemaining()).isEqualTo(10);
        assertThat(product.getStock()).isEqualTo(95);
        assertThat(sale.getStatus()).isEqualTo(DocumentStatus.REVERSED);
        assertThat(line.getQuantity()).isEqualTo(5);                       // history still shows what was sold
        assertThat((BigDecimal) result.get("refundDue")).isEqualByComparingTo("20.00");

        ArgumentCaptor<InventoryMovement> movements = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(inventoryMovementRepository, times(2)).save(movements.capture());
        assertThat(movements.getAllValues()).allSatisfy(m ->
                assertThat(m.getMovementType()).isEqualTo(MovementType.SALE_REVERSAL));

        verify(auditService).record(eq(AuditAction.SALE_REVERSED), eq("Sale"), eq(100L),
                eq("wrong customer"), anyString());
    }

    @Test
    void reversalNeedsAReason() {
        assertThatThrownBy(() -> saleService.reverseSale(100L, "  "))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("reason");

        verify(auditService, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void aSaleCannotBeReversedTwice() {
        sale.setStatus(DocumentStatus.REVERSED);
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));

        assertThatThrownBy(() -> saleService.reverseSale(100L, "again"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("posted");

        verify(saleItemRepository, never()).findBySaleId(any());
    }

    @Test
    void reversingACreditSaleClearsTheDebtAndOwesBackOnlyWhatWasPaid() {
        sale.setPaymentStatus(PaymentStatus.PENDING);
        sale.setFinalAmount(new BigDecimal("50.00"));
        Debt debt = new Debt();
        debt.setSale(sale);
        debt.setAmountOwed(new BigDecimal("50.00"));
        debt.setAmountPaid(new BigDecimal("20.00"));
        debt.setPaymentStatus(PaymentStatus.PENDING);
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of());
        when(debtRepository.findBySaleId(100L)).thenReturn(Optional.of(debt));

        Map<String, Object> result = saleService.reverseSale(100L, "customer cancelled");

        assertThat(debt.getAmountOwed()).isEqualByComparingTo("20.00");   // nothing left outstanding
        assertThat(debt.getPaymentStatus()).isEqualTo(PaymentStatus.SETTLED);
        assertThat((BigDecimal) result.get("refundDue")).isEqualByComparingTo("20.00");
    }

    @Test
    void reversingAnUnpaidCreditSaleOwesNothingBack() {
        sale.setPaymentStatus(PaymentStatus.PENDING);
        sale.setFinalAmount(new BigDecimal("50.00"));
        Debt debt = new Debt();
        debt.setSale(sale);
        debt.setAmountOwed(new BigDecimal("50.00"));
        debt.setAmountPaid(BigDecimal.ZERO);
        debt.setPaymentStatus(PaymentStatus.PENDING);
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of());
        when(debtRepository.findBySaleId(100L)).thenReturn(Optional.of(debt));

        Map<String, Object> result = saleService.reverseSale(100L, "customer cancelled");

        assertThat(debt.getAmountOwed()).isEqualByComparingTo("0.00");
        assertThat((BigDecimal) result.get("refundDue")).isEqualByComparingTo("0.00");
    }

    @Test
    void aReversedSaleCannotBeReturnedAgainstOrEdited() {
        sale.setStatus(DocumentStatus.REVERSED);
        SaleItem line = soldLine(10, 2, "4.00", "4.00");
        when(saleItemRepository.findById(10L)).thenReturn(Optional.of(line));
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));

        assertThatThrownBy(() -> saleService.processReturn(new ReturnRequestDTO(100L, 10L, 1, "x")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("posted");

        assertThatThrownBy(() -> saleService.editSale(new EditSaleRequestDTO(
                100L, "fix", updatedSale("0.00", "0.00", "0.00"), List.of())))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("posted");

        verify(productBatchRepository, never()).save(any());
    }

    // ---------- edit = reverse and re-post ----------

    private void givenReplacementSaleGetsId(long id, String code) {
        when(saleRepository.save(any(Sale.class))).thenAnswer(inv -> {
            Sale s = inv.getArgument(0);
            if (s.getId() == null) s.setId(id);
            return s;
        });
        lenient().when(documentNumberService.nextSaleCode(any(LocalDateTime.class))).thenReturn(code);
    }

    private SaleItem requestedLine(int qty, String unitPrice) {
        SaleItem line = new SaleItem();
        line.setProduct(product);
        line.setQuantity(qty);
        line.setUnitPrice(new BigDecimal(unitPrice));
        line.setDiscount(BigDecimal.ZERO);
        return line;
    }

    @Test
    void editReversesTheOriginalAndPostsACorrectedSaleWithItsOwnNumber() {
        ProductBatch a = batch(1, 7, "2.00", now.plusDays(30));
        ProductBatch b = batch(2, 8, "3.00", now.plusDays(60));
        ProductBatch fresh = batch(3, 20, "2.50", now.plusDays(90));
        SaleItem oldLine = soldLine(10, 5, "4.00", "12.00");
        sale.setFinalAmount(new BigDecimal("20.00"));          // paid in full, cash
        sale.setDate(now.minusDays(2));
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of(oldLine));
        givenAllocations(oldLine, allocation(2, oldLine, b, 2, "3.00"), allocation(1, oldLine, a, 3, "2.00"));
        when(productBatchRepository.findSellableBatchesFefo(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(fresh));
        givenReplacementSaleGetsId(200L, "20261121-0002");

        Sale input = updatedSale("0.00", "0.00", "0.00");
        Map<String, Object> result = saleService.editSale(new EditSaleRequestDTO(
                100L, "customer wanted 3, not 5", input, List.of(requestedLine(3, "4.00"))));

        assertThat(sale.getStatus()).isEqualTo(DocumentStatus.REVERSED);
        assertThat(a.getQuantityRemaining()).isEqualTo(10);                 // original stock came back
        assertThat(fresh.getQuantityRemaining()).isEqualTo(17);             // corrected sale took 3
        assertThat(result.get("newSaleCode")).isEqualTo("20261121-0001-R1");
        verify(documentNumberService, never()).nextSaleCode(any(LocalDateTime.class));   // the counter is untouched
        assertThat((BigDecimal) result.get("newTotal")).isEqualByComparingTo("12.00");
        assertThat((BigDecimal) result.get("alreadyPaid")).isEqualByComparingTo("20.00");
        assertThat((BigDecimal) result.get("balance")).isEqualByComparingTo("-8.00");   // refund 8.00

        ArgumentCaptor<Sale> saved = ArgumentCaptor.forClass(Sale.class);
        verify(saleRepository, org.mockito.Mockito.atLeastOnce()).save(saved.capture());
        Sale replacement = saved.getAllValues().stream()
                .filter(s -> Long.valueOf(200L).equals(s.getId())).findFirst().orElseThrow();
        assertThat(replacement.getStatus()).isEqualTo(DocumentStatus.POSTED);
        assertThat(replacement.getReversalOfId()).isEqualTo(100L);
        assertThat(replacement.getDate()).isEqualTo(sale.getDate());
    }

    @Test
    void editNeedsAReasonAndChangesNothingWithoutOne() {
        assertThatThrownBy(() -> saleService.editSale(new EditSaleRequestDTO(
                100L, " ", updatedSale("0.00", "0.00", "0.00"), List.of(requestedLine(1, "4.00")))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("reason");

        assertThat(sale.getStatus()).isEqualTo(DocumentStatus.POSTED);
        verify(documentNumberService, never()).nextSaleCode(any());
    }

    @Test
    void paymentsAlreadyMadeOnACreditSaleCarryOverToTheCorrectedSale() {
        Customer customer = new Customer();
        customer.setId(1L);
        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
        sale.setCustomer(customer);
        sale.setPaymentStatus(PaymentStatus.PENDING);
        sale.setPaymentTerm(PaymentTerm.values()[0]);
        sale.setFinalAmount(new BigDecimal("50.00"));
        Debt oldDebt = new Debt();
        oldDebt.setSale(sale);
        oldDebt.setAmountOwed(new BigDecimal("50.00"));
        oldDebt.setAmountPaid(new BigDecimal("20.00"));
        oldDebt.setPaymentStatus(PaymentStatus.PENDING);

        ProductBatch fresh = batch(3, 20, "2.50", now.plusDays(90));
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of());
        when(debtRepository.findBySaleId(100L)).thenReturn(Optional.of(oldDebt));
        when(productBatchRepository.findSellableBatchesFefo(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(fresh));
        givenReplacementSaleGetsId(200L, "20261121-0002");

        Debt newDebt = new Debt();
        newDebt.setAmountOwed(new BigDecimal("40.00"));
        newDebt.setAmountPaid(BigDecimal.ZERO);
        newDebt.setPaymentStatus(PaymentStatus.PENDING);
        when(debtRepository.findBySaleId(200L)).thenReturn(Optional.of(newDebt));

        Sale input = updatedSale("0.00", "0.00", "0.00");
        input.setPaymentStatus(PaymentStatus.PENDING);
        input.setPaymentTerm(sale.getPaymentTerm());
        Map<String, Object> result = saleService.editSale(new EditSaleRequestDTO(
                100L, "wrong quantity", input, List.of(requestedLine(10, "4.00"))));

        assertThat(newDebt.getAmountPaid()).isEqualByComparingTo("20.00");     // the earlier payment moved over
        assertThat(newDebt.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat((BigDecimal) result.get("balance")).isEqualByComparingTo("20.00");   // 40 total, 20 paid

        verify(paymentService).moveAllocations(same(oldDebt), same(newDebt), eq(new BigDecimal("20.00")));
    }

    @Test
    void anEditKeepsTheOverallDiscountAndPassesTheApprovalToTheOverrideCheck() {
        ProductBatch a = batch(1, 7, "2.00", now.plusDays(30));
        ProductBatch b = batch(2, 8, "3.00", now.plusDays(60));
        ProductBatch fresh = batch(3, 20, "2.50", now.plusDays(90));
        SaleItem oldLine = soldLine(10, 5, "4.00", "12.00");
        sale.setFinalAmount(new BigDecimal("20.00"));
        sale.setDate(now.minusDays(2));
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of(oldLine));
        givenAllocations(oldLine, allocation(2, oldLine, b, 2, "3.00"), allocation(1, oldLine, a, 3, "2.00"));
        when(productBatchRepository.findSellableBatchesFefo(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(fresh));
        givenReplacementSaleGetsId(200L, "20261121-0002");

        ApprovalDTO approval = new ApprovalDTO();
        Map<String, Object> result = saleService.editSale(new EditSaleRequestDTO(
                100L, "owner gave a discount", updatedSale("0.00", "0.00", "0.00"),
                List.of(requestedLine(3, "4.00")), approval, new BigDecimal("2.00")));

        // 3 x 4.00 = 12.00, less the 2.00 overall discount
        assertThat((BigDecimal) result.get("newTotal")).isEqualByComparingTo("10.00");

        ArgumentCaptor<BigDecimal> overall = ArgumentCaptor.forClass(BigDecimal.class);
        verify(priceOverrideService).authorise(any(), any(), overall.capture(), eq(approval));
        assertThat(overall.getValue()).isEqualByComparingTo("2.00");
    }

    @Test
    void anEditWithAnOverrideIsRefusedWithoutApprovalAndPostsNothing() {
        sale.setFinalAmount(new BigDecimal("20.00"));
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of());
        when(priceOverrideService.authorise(any(), any(), any(), any()))
                .thenThrow(new AccessDeniedException("This action needs a manager's approval"));

        assertThatThrownBy(() -> saleService.editSale(new EditSaleRequestDTO(
                100L, "cheaper for a regular", updatedSale("0.00", "0.00", "0.00"),
                List.of(requestedLine(1, "3.00")))))
                .isInstanceOf(AccessDeniedException.class);

        verify(documentNumberService, never()).nextSaleCode(any());
    }

    // ---------- selling beyond stock ----------

    private SaleRequestDTO saleOf(SaleItem line) {
        Sale s = new Sale();
        s.setPaymentStatus(PaymentStatus.SETTLED);
        return new SaleRequestDTO(s, new java.util.ArrayList<>(List.of(line)));
    }

    @Test
    void aShortageIsRefusedWithTheNumbersUnlessTheBrowserAsksToSellAnyway() {
        ProductBatch only = batch(1, 7, "2.00", now.plusDays(30));
        when(productBatchRepository.findSellableBatchesFefo(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(only));
        givenReplacementSaleGetsId(200L, "20261125-0001");

        assertThatThrownBy(() -> saleService.createWithItems(saleOf(requestedLine(12, "4.00"))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("need 12")
                .hasMessageContaining("only 7 available")
                .hasMessageContaining("Short by 5");

        assertThat(only.getQuantityRemaining()).isEqualTo(7);
        verifyNoInteractions(negativeStockOverrideService);
    }

    @Test
    void sellingAnywayTakesWhatTheBatchesHaveAndLeavesTheRestCostPending() {
        ProductBatch only = batch(1, 7, "2.00", now.plusDays(30));
        when(productBatchRepository.findSellableBatchesFefo(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(only));
        givenReplacementSaleGetsId(200L, "20261125-0001");
        SaleItem line = requestedLine(12, "4.00");
        SaleRequestDTO request = saleOf(line);
        ApprovalDTO approval = new ApprovalDTO();
        request.setAllowNegativeStock(true);
        request.setNegativeStockReason("purchase not entered yet");
        request.setApproval(approval);

        saleService.createWithItems(request);

        assertThat(only.getQuantityRemaining()).isEqualTo(0);
        assertThat(product.getStock()).isEqualTo(78);                    // 90 - 12, nothing hidden
        assertThat(line.getCost()).isEqualByComparingTo("14.00");        // only the 7 units that have a batch

        ArgumentCaptor<SaleItemAllocation> allocations = ArgumentCaptor.forClass(SaleItemAllocation.class);
        verify(saleItemAllocationRepository, times(2)).save(allocations.capture());
        SaleItemAllocation fromBatch = allocations.getAllValues().get(0);
        SaleItemAllocation pending = allocations.getAllValues().get(1);
        assertThat(fromBatch.getBatch()).isSameAs(only);
        assertThat(fromBatch.getQuantity()).isEqualTo(7);
        assertThat(pending.getBatch()).isNull();
        assertThat(pending.getQuantity()).isEqualTo(5);
        assertThat(pending.getUnitCost()).isEqualByComparingTo("0");
        assertThat(pending.isCostPending()).isTrue();

        ArgumentCaptor<InventoryMovement> movements = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(inventoryMovementRepository, times(2)).save(movements.capture());
        InventoryMovement pendingMove = movements.getAllValues().get(1);
        assertThat(pendingMove.getBatch()).isNull();
        assertThat(pendingMove.getQuantityChange()).isEqualTo(-5);

        verify(negativeStockOverrideService).authorise(approval, "purchase not entered yet");
        verify(negativeStockOverrideService).record(eq(200L), eq("purchase not entered yet"),
                contains("5 beyond stock"));
    }

    @Test
    void aRefusedSellAnywayStopsTheSaleBeforeAnyStockMoves() {
        ProductBatch only = batch(1, 7, "2.00", now.plusDays(30));
        when(productBatchRepository.findSellableBatchesFefo(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(only));
        givenReplacementSaleGetsId(200L, "20261125-0001");
        doThrow(new AccessDeniedException("This action needs a manager's approval"))
                .when(negativeStockOverrideService).authorise(any(), any());
        SaleRequestDTO request = saleOf(requestedLine(12, "4.00"));
        request.setAllowNegativeStock(true);
        request.setNegativeStockReason("purchase not entered yet");

        assertThatThrownBy(() -> saleService.createWithItems(request))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(only.getQuantityRemaining()).isEqualTo(7);
        verify(saleItemAllocationRepository, never()).save(any());
    }

    @Test
    void theSellAnywayFlagDoesNothingWhenThereIsEnoughStock() {
        ProductBatch plenty = batch(1, 20, "2.00", now.plusDays(30));
        when(productBatchRepository.findSellableBatchesFefo(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(plenty));
        givenReplacementSaleGetsId(200L, "20261125-0001");
        SaleRequestDTO request = saleOf(requestedLine(3, "4.00"));
        request.setAllowNegativeStock(true);

        saleService.createWithItems(request);

        assertThat(plenty.getQuantityRemaining()).isEqualTo(17);
        verify(saleItemAllocationRepository, times(1)).save(any());
        verifyNoInteractions(negativeStockOverrideService);
    }

    // ---------- pending (cost not known yet) goods ----------

    @Test
    void returningPendingGoodsShrinksThePendingPartAndPutsTheStockBack() {
        ProductBatch a = batch(1, 7, "2.00", now.plusDays(30));
        SaleItem line = soldLine(10, 5, "4.00", "6.00");          // 3 from the batch at 2.00, 2 cost pending
        SaleItemAllocation pending = allocation(2, line, null, 2, "0.00");
        when(saleItemRepository.findById(10L)).thenReturn(Optional.of(line));
        givenAllocations(line, pending, allocation(1, line, a, 3, "2.00"));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of(line));

        saleService.processReturn(new ReturnRequestDTO(100L, 10L, 2, "customer changed mind"));

        assertThat(a.getQuantityRemaining()).isEqualTo(7);          // the batch is untouched
        assertThat(product.getStock()).isEqualTo(92);               // the 2 are back, cancelling part of the shortfall
        assertThat(line.getCost()).isEqualByComparingTo("6.00");    // the pending units never had a cost
        verify(saleItemAllocationRepository).delete(pending);

        ArgumentCaptor<InventoryMovement> movement = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(inventoryMovementRepository).save(movement.capture());
        assertThat(movement.getValue().getBatch()).isNull();
        assertThat(movement.getValue().getQuantityChange()).isEqualTo(2);
    }

    @Test
    void reversingASaleWithPendingGoodsPutsEverythingBack() {
        ProductBatch a = batch(1, 7, "2.00", now.plusDays(30));
        SaleItem line = soldLine(10, 5, "4.00", "6.00");
        sale.setFinalAmount(new BigDecimal("20.00"));
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of(line));
        givenAllocations(line, allocation(2, line, null, 2, "0.00"), allocation(1, line, a, 3, "2.00"));

        saleService.reverseSale(100L, "wrong customer");

        assertThat(a.getQuantityRemaining()).isEqualTo(10);
        assertThat(product.getStock()).isEqualTo(95);
        assertThat(line.getCost()).isEqualByComparingTo("0.00");
    }

    @SuppressWarnings("unchecked")
    @Test
    void returnInfoCopesWithAPendingAllocation() {
        SaleItem line = soldLine(10, 5, "4.00", "6.00");
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of(line));
        when(saleItemAllocationRepository.findBySaleItemId(10L))
                .thenReturn(List.of(allocation(2, line, null, 2, "0.00")));

        Map<String, Object> info = saleService.getReturnInfo(100L);

        List<Map<String, Object>> items = (List<Map<String, Object>>) info.get("items");
        List<Map<String, Object>> allocations = (List<Map<String, Object>>) items.get(0).get("allocations");
        assertThat(allocations.get(0).get("costPending")).isEqualTo(true);
        assertThat(allocations.get(0).get("batchId")).isNull();
    }
}