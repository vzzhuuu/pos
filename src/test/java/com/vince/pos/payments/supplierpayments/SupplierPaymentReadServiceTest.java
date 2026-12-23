package com.vince.pos.payments.supplierpayments;

import com.vince.pos.partners.Supplier;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.payments.accounts.PaymentAccount;
import com.vince.pos.payments.accounts.PaymentMethod;
import com.vince.pos.payments.payables.Payable;
import com.vince.pos.payments.payables.PayableRepository;
import com.vince.pos.purchasing.Purchase;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplierPaymentReadServiceTest {

    @Mock SupplierPaymentRepository paymentRepository;
    @Mock SupplierPaymentAllocationRepository allocationRepository;
    @Mock SupplierPaymentLineRepository lineRepository;
    @Mock PayableRepository payableRepository;
    @InjectMocks SupplierPaymentReadService service;

    private Supplier supplier;
    private Payable payable;

    @BeforeEach
    void setUp() {
        supplier = new Supplier(3L, "Fresh Wholesale", "1", "x");
        Purchase purchase = new Purchase();
        purchase.setId(107L);
        purchase.setSupplierInvoiceNumber("SI-100");
        purchase.setDate(LocalDateTime.of(2026, 12, 1, 9, 0));
        payable = new Payable();
        payable.setId(7L);
        payable.setPurchase(purchase);
        payable.setSupplier(supplier);
        payable.setAmountOwed(new BigDecimal("100.00"));
        payable.setAmountPaid(new BigDecimal("70.00"));
        payable.setPaymentStatus(PaymentStatus.PARTIAL);
    }

    private SupplierPayment payment(long id, String number, DocumentStatus status, String amount) {
        SupplierPayment p = new SupplierPayment();
        p.setId(id);
        p.setPaymentNumber(number);
        p.setSupplier(supplier);
        p.setStatus(status);
        p.setAmount(new BigDecimal(amount));
        p.setCreatedBy("owner1");
        return p;
    }

    private SupplierPaymentLine bankLine(SupplierPayment payment, String amount) {
        PaymentMethod method = new PaymentMethod();
        method.setName("Bank transfer");
        PaymentAccount shop = new PaymentAccount();
        shop.setName("Main BCA");
        shop.setBankName("BCA");
        shop.setAccountNumber("111");
        SupplierPaymentLine line = new SupplierPaymentLine();
        line.setPayment(payment);
        line.setMethod(method);
        line.setAccount(shop);
        line.setToBankName("Mandiri");
        line.setToAccountNumber("999");
        line.setToAccountHolder("PT Fresh");
        line.setAmount(new BigDecimal(amount));
        line.setReference("TRX-9");
        return line;
    }

    @Test
    void theHistoryOfAnInvoiceListsEachPaymentWithItsMethods() {
        SupplierPayment first = payment(1L, "PAY-A", DocumentStatus.POSTED, "100.00");
        when(payableRepository.findById(7L)).thenReturn(Optional.of(payable));
        when(allocationRepository.findByPayableIdOrderByIdAsc(7L)).thenReturn(List.of(
                new SupplierPaymentAllocation(1L, first, payable, new BigDecimal("30.00"))));
        when(lineRepository.findByPaymentId(1L)).thenReturn(List.of(bankLine(first, "100.00")));

        List<PayablePaymentDTO> history = service.paymentsForPayable(7L);

        assertThat(history).hasSize(1);
        assertThat(history.get(0).paymentNumber()).isEqualTo("PAY-A");
        assertThat(history.get(0).amount()).isEqualByComparingTo("30.00");
        assertThat(history.get(0).paymentTotal()).isEqualByComparingTo("100.00");
        assertThat(history.get(0).methods()).containsExactly(
                "Bank transfer from Main BCA to Mandiri 999 (ref TRX-9)");
    }

    @Test
    void theHistoryOfAnInvoiceThatDoesNotExistIsRefused() {
        when(payableRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.paymentsForPayable(404L))
                .isInstanceOf(ValidationException.class).hasMessageContaining("not found");
    }

    @Test
    void theDetailCountsOnlyEarlierPaymentsThatStillStand() {
        SupplierPayment earlierOk = payment(1L, "PAY-A", DocumentStatus.POSTED, "30.00");
        SupplierPayment earlierVoided = payment(2L, "PAY-B", DocumentStatus.REVERSED, "20.00");
        SupplierPayment thisOne = payment(3L, "PAY-C", DocumentStatus.POSTED, "40.00");
        thisOne.setNote("monthly settle");
        SupplierPaymentAllocation a1 = new SupplierPaymentAllocation(1L, earlierOk, payable, new BigDecimal("30.00"));
        SupplierPaymentAllocation a2 = new SupplierPaymentAllocation(2L, earlierVoided, payable, new BigDecimal("20.00"));
        SupplierPaymentAllocation a3 = new SupplierPaymentAllocation(3L, thisOne, payable, new BigDecimal("40.00"));
        when(paymentRepository.findById(3L)).thenReturn(Optional.of(thisOne));
        when(allocationRepository.findByPaymentId(3L)).thenReturn(List.of(a3));
        when(allocationRepository.findByPayableIdOrderByIdAsc(7L)).thenReturn(List.of(a1, a2, a3));
        when(lineRepository.findByPaymentId(3L)).thenReturn(List.of(bankLine(thisOne, "40.00")));

        SupplierPaymentDetailDTO detail = service.detail(3L);

        assertThat(detail.paymentNumber()).isEqualTo("PAY-C");
        assertThat(detail.supplierName()).isEqualTo("Fresh Wholesale");
        assertThat(detail.note()).isEqualTo("monthly settle");
        SupplierPaymentDetailDTO.Invoice invoice = detail.invoices().get(0);
        assertThat(invoice.invoice()).isEqualTo("purchase SI-100");
        assertThat(invoice.total()).isEqualByComparingTo("100.00");
        assertThat(invoice.paidBefore()).isEqualByComparingTo("30.00");     // the voided 20.00 is not counted
        assertThat(invoice.paidNow()).isEqualByComparingTo("40.00");
        assertThat(invoice.remainingAfter()).isEqualByComparingTo("30.00");
        assertThat(invoice.earlierPayments()).containsExactly("PAY-A");
        assertThat(detail.remainingAfter()).isEqualByComparingTo("30.00");

        SupplierPaymentDetailDTO.Method method = detail.methods().get(0);
        assertThat(method.shopAccount()).isEqualTo("Main BCA");
        assertThat(method.shopAccountNumber()).isEqualTo("111");
        assertThat(method.toBank()).isEqualTo("Mandiri");
        assertThat(method.toAccountNumber()).isEqualTo("999");
        assertThat(method.toAccountHolder()).isEqualTo("PT Fresh");
        assertThat(method.reference()).isEqualTo("TRX-9");
    }

    @Test
    void aVoidedPaymentShowsWhoWhenAndWhy() {
        SupplierPayment voided = payment(5L, "PAY-V", DocumentStatus.REVERSED, "40.00");
        voided.setReversedAt(LocalDateTime.of(2026, 12, 23, 15, 0));
        voided.setReversedBy("owner1");
        voided.setReverseReason("paid the wrong supplier");
        when(paymentRepository.findById(5L)).thenReturn(Optional.of(voided));

        SupplierPaymentDetailDTO detail = service.detail(5L);

        assertThat(detail.status()).isEqualTo("REVERSED");
        assertThat(detail.reversedBy()).isEqualTo("owner1");
        assertThat(detail.reverseReason()).isEqualTo("paid the wrong supplier");
        assertThat(detail.reversedAt()).isNotNull();
    }

    @Test
    void theDetailOfAPaymentThatDoesNotExistIsRefused() {
        when(paymentRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.detail(404L))
                .isInstanceOf(ValidationException.class).hasMessageContaining("not found");
    }
}