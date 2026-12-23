package com.vince.pos.payments.supplierpayments;

import com.vince.pos.partners.Supplier;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.payments.payables.Payable;
import com.vince.pos.payments.payables.PayableRepository;
import com.vince.pos.payments.payables.PayableService;
import com.vince.pos.purchasing.Purchase;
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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplierPaymentRecordServiceTest {

    @Mock PayableRepository payableRepository;
    @Mock PayableService payableService;
    @Mock SupplierPaymentService paymentService;
    @Mock SupplierPaymentRepository paymentRepository;
    @Mock SupplierPaymentAllocationRepository allocationRepository;
    @InjectMocks SupplierPaymentRecordService service;

    private Supplier supplier;
    private Payable a, b, c;

    private Payable payable(long id, Supplier owner, int day) {
        Purchase purchase = new Purchase();
        purchase.setId(id + 100);
        purchase.setDate(LocalDateTime.of(2026, 12, day, 9, 0));
        Payable p = new Payable();
        p.setId(id);
        p.setPurchase(purchase);
        p.setSupplier(owner);
        p.setAmountOwed(new BigDecimal("100.00"));
        p.setAmountPaid(new BigDecimal("0.00"));
        p.setPaymentStatus(PaymentStatus.PENDING);
        when(payableRepository.findById(id)).thenReturn(Optional.of(p));
        return p;
    }

    @BeforeEach
    void setUp() {
        supplier = new Supplier(3L, "Fresh Wholesale", "03 5550 1111", "4 Dock Rd");
    }

    private void givenOneLineOf(String amount) {
        SupplierPaymentLine line = new SupplierPaymentLine();
        line.setAmount(new BigDecimal(amount));
        when(paymentService.buildLine(any(SupplierPaymentLineRequestDTO.class), any(Supplier.class)))
                .thenReturn(line);
    }

    private void givenSavingWorks() {
        SupplierPayment saved = new SupplierPayment();
        saved.setId(99L);
        saved.setPaymentNumber("PAY-20261223-0001");
        when(paymentService.createPayment(any(), any(), any(), any(), any())).thenReturn(saved);
    }

    private SupplierPaymentRequestDTO request(Long supplierId, String key,
                                              SupplierPaymentRequestDTO.Invoice... invoices) {
        List<SupplierPaymentLineRequestDTO> lines = List.of(
                new SupplierPaymentLineRequestDTO(null, null, null, new BigDecimal("1.00"), null, null, null));
        return new SupplierPaymentRequestDTO(supplierId, List.of(invoices), lines, null, key, null);
    }

    private SupplierPaymentRequestDTO.Invoice invoice(Payable p, String amount) {
        return new SupplierPaymentRequestDTO.Invoice(p.getId(), amount == null ? null : new BigDecimal(amount));
    }

    @Test
    void typedAmountsComeFirstThenTheRestFillsTheOldestInvoicesFirst() {
        a = payable(1L, supplier, 1);     // oldest
        b = payable(2L, supplier, 5);     // newest, but typed
        c = payable(3L, supplier, 3);
        givenOneLineOf("150.00");
        givenSavingWorks();

        SupplierPaymentResult result = service.record(
                request(3L, null, invoice(b, "30.00"), invoice(a, null), invoice(c, null)));

        ArgumentCaptor<List<PayableShare>> shares = ArgumentCaptor.forClass(List.class);
        verify(paymentService).createPayment(eq(supplier), any(), shares.capture(), any(), any());
        assertThat(shares.getValue()).extracting(PayableShare::payable).containsExactly(b, a, c);
        assertThat(shares.getValue().get(0).amount()).isEqualByComparingTo("30.00");
        assertThat(shares.getValue().get(1).amount()).isEqualByComparingTo("100.00");
        assertThat(shares.getValue().get(2).amount()).isEqualByComparingTo("20.00");

        verify(payableService).applyPayment(eq(b), eq(new BigDecimal("30.00")), eq("PAY-20261223-0001"));
        verify(payableService).applyPayment(eq(a), eq(new BigDecimal("100.00")), eq("PAY-20261223-0001"));
        verify(payableService).applyPayment(eq(c), eq(new BigDecimal("20.00")), eq("PAY-20261223-0001"));
        assertThat(result.paymentNumber()).isEqualTo("PAY-20261223-0001");
        assertThat(result.total()).isEqualByComparingTo("150.00");
        assertThat(result.invoices()).hasSize(3);
    }

    @Test
    void moneyBeyondTheInvoicesIsRefusedAndNothingIsSaved() {
        a = payable(1L, supplier, 1);
        givenOneLineOf("150.00");

        assertThatThrownBy(() -> service.record(request(3L, null, invoice(a, null))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("only take 100.00");
        verify(paymentService, never()).createPayment(any(), any(), any(), any(), any());
    }

    @Test
    void typedAmountsAddingUpToMoreThanWasPaidAreRefused() {
        a = payable(1L, supplier, 1);
        b = payable(2L, supplier, 2);
        givenOneLineOf("100.00");

        assertThatThrownBy(() -> service.record(request(3L, null, invoice(a, "60.00"), invoice(b, "60.00"))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("add up to more than");
        verify(paymentService, never()).createPayment(any(), any(), any(), any(), any());
    }

    @Test
    void anInvoiceOfAnotherSupplierIsRefused() {
        a = payable(1L, new Supplier(99L, "Other", "1", "x"), 1);

        assertThatThrownBy(() -> service.record(request(3L, null, invoice(a, null))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("different supplier");
    }

    @Test
    void theSameInvoiceListedTwiceIsRefused() {
        a = payable(1L, supplier, 1);

        assertThatThrownBy(() -> service.record(request(3L, null, invoice(a, null), invoice(a, null))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("listed twice");
    }

    @Test
    void repeatingTheSameRequestKeyHandsBackTheFirstPayment() {
        Purchase purchase = new Purchase();
        purchase.setId(101L);
        Payable paid = new Payable();
        paid.setId(1L);
        paid.setPurchase(purchase);
        paid.setAmountOwed(new BigDecimal("100.00"));
        paid.setAmountPaid(new BigDecimal("40.00"));
        paid.setPaymentStatus(PaymentStatus.PARTIAL);

        SupplierPayment first = new SupplierPayment();
        first.setId(99L);
        first.setPaymentNumber("PAY-20261223-0001");
        first.setAmount(new BigDecimal("40.00"));
        SupplierPaymentAllocation allocation = new SupplierPaymentAllocation(null, first, paid, new BigDecimal("40.00"));
        when(paymentRepository.findByIdempotencyKey("k1")).thenReturn(Optional.of(first));
        when(allocationRepository.findByPaymentId(99L)).thenReturn(List.of(allocation));

        SupplierPaymentResult result = service.record(
                request(3L, "k1", new SupplierPaymentRequestDTO.Invoice(1L, null)));

        assertThat(result.paymentNumber()).isEqualTo("PAY-20261223-0001");
        assertThat(result.invoices()).hasSize(1);
        assertThat(result.invoices().get(0).remaining()).isEqualByComparingTo("60.00");
        verify(paymentService, never()).createPayment(any(), any(), any(), any(), any());
    }

    @Test
    void aSupplierMethodsAndInvoicesAreAllRequired() {
        assertThatThrownBy(() -> service.record(request(null, null,
                new SupplierPaymentRequestDTO.Invoice(1L, null))))
                .hasMessageContaining("Pick a supplier");
        assertThatThrownBy(() -> service.record(new SupplierPaymentRequestDTO(
                3L, List.of(new SupplierPaymentRequestDTO.Invoice(1L, null)), List.of(), null, null, null)))
                .hasMessageContaining("payment method");
        assertThatThrownBy(() -> service.record(new SupplierPaymentRequestDTO(
                3L, List.of(), List.of(new SupplierPaymentLineRequestDTO(null, null, null,
                new BigDecimal("1.00"), null, null, null)), null, null, null)))
                .hasMessageContaining("at least one invoice");
    }
}