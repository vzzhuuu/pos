package com.vince.pos.sales;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.catalog.ProductUnit;
import com.vince.pos.catalog.ProductUnitRepository;
import com.vince.pos.inventory.InventoryMovement;
import com.vince.pos.inventory.InventoryMovementRepository;
import com.vince.pos.inventory.MovementType;
import com.vince.pos.inventory.ProductBatch;
import com.vince.pos.inventory.ProductBatchRepository;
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

    // ---------- edits ----------

    @Test
    void removingALineGivesAllItsStockBackAndDropsItFromTheTotal() {
        ProductBatch b = batch(1, 8, "2.00", now.plusDays(30));
        SaleItem removed = soldLine(10, 2, "4.00", "4.00");
        SaleItem kept = soldLine(11, 1, "5.00", "3.00");
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));
        when(saleItemRepository.findById(10L)).thenReturn(Optional.of(removed));
        givenAllocations(removed, allocation(1, removed, b, 2, "2.00"));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of(kept));   // what the database holds afterwards

        saleService.editSale(new EditSaleRequestDTO(
                100L, updatedSale("0.00", "0.00", "0.00"), List.of(10L), List.of(), List.of()));

        assertThat(b.getQuantityRemaining()).isEqualTo(10);
        assertThat(product.getStock()).isEqualTo(92);
        verify(saleItemRepository).delete(removed);
        assertThat(sale.getTotal()).isEqualByComparingTo("5.00");
        assertThat(sale.getFinalAmount()).isEqualByComparingTo("5.00");
    }

    @Test
    void loweringTheQuantityRestoresOnlyTheDifference() {
        ProductBatch b = batch(1, 5, "2.00", now.plusDays(30));
        SaleItem line = soldLine(10, 5, "4.00", "10.00");
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));
        when(saleItemRepository.findById(10L)).thenReturn(Optional.of(line));
        givenAllocations(line, allocation(1, line, b, 5, "2.00"));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of(line));

        SaleItem change = soldLine(10, 3, "4.00", "0.00");        // browser sends id, quantity, price, discount

        saleService.editSale(new EditSaleRequestDTO(
                100L, updatedSale("0.00", "0.00", "0.00"), List.of(), List.of(change), List.of()));

        assertThat(b.getQuantityRemaining()).isEqualTo(7);
        assertThat(product.getStock()).isEqualTo(92);
        assertThat(line.getQuantity()).isEqualTo(3);
        assertThat(line.getSubtotal()).isEqualByComparingTo("12.00");
        assertThat(line.getCost()).isEqualByComparingTo("6.00");
        assertThat(sale.getTotal()).isEqualByComparingTo("12.00");
    }

    @Test
    void raisingTheQuantityTakesTheExtraFromFefoStockAndAddsItsCost() {
        ProductBatch original = batch(1, 8, "2.00", now.plusDays(30));
        ProductBatch fresh = batch(2, 10, "3.00", now.plusDays(90));
        SaleItem line = soldLine(10, 2, "4.00", "4.00");          // 2 x 2.00 so far
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));
        when(saleItemRepository.findById(10L)).thenReturn(Optional.of(line));
        when(productBatchRepository.findSellableBatchesFefo(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(fresh));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of(line));

        SaleItem change = soldLine(10, 4, "4.00", "0.00");

        saleService.editSale(new EditSaleRequestDTO(
                100L, updatedSale("0.00", "0.00", "0.00"), List.of(), List.of(change), List.of()));

        assertThat(fresh.getQuantityRemaining()).isEqualTo(8);
        assertThat(original.getQuantityRemaining()).isEqualTo(8);
        assertThat(product.getStock()).isEqualTo(88);
        assertThat(line.getQuantity()).isEqualTo(4);
        assertThat(line.getSubtotal()).isEqualByComparingTo("16.00");
        assertThat(line.getCost()).isEqualByComparingTo("10.00");   // 4.00 + 2 x 3.00
    }

    @Test
    void finalAmountIsTotalMinusDiscountPlusTax() {
        SaleItem line = soldLine(10, 2, "4.00", "4.00");
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));
        when(saleItemRepository.findBySaleId(100L)).thenReturn(List.of(line));

        saleService.editSale(new EditSaleRequestDTO(
                100L, updatedSale("1.00", "0.50", "8.00"), List.of(), List.of(), List.of()));

        assertThat(sale.getTotal()).isEqualByComparingTo("8.00");
        assertThat(sale.getDiscount()).isEqualByComparingTo("1.00");
        assertThat(sale.getFinalAmount()).isEqualByComparingTo("7.50");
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
                100L, updatedSale("0.00", "0.00", "0.00"), List.of(), List.of(), List.of())))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("posted");

        verify(productBatchRepository, never()).save(any());
    }
}