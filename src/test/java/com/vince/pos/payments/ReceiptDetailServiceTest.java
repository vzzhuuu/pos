package com.vince.pos.payments;

import com.vince.pos.partners.Customer;
import com.vince.pos.payments.accounts.PaymentAccount;
import com.vince.pos.payments.accounts.PaymentMethod;
import com.vince.pos.payments.debts.Debt;
import com.vince.pos.payments.receipts.*;
import com.vince.pos.sales.Sale;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReceiptDetailServiceTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private PaymentAllocationRepository allocationRepository;
    @Mock private PaymentLineRepository lineRepository;

    @InjectMocks private ReceiptDetailService service;

    private Debt debt;
    private Payment thisReceipt;
    private PaymentAllocation thisAllocation;

    @BeforeEach
    void setUp() {
        Customer customer = new Customer();
        customer.setId(7L);
        customer.setName("Anna");

        Sale sale = new Sale();
        sale.setSaleCode("20261201-0001");
        sale.setDate(LocalDateTime.of(2026, 12, 1, 9, 0));
        debt = new Debt();
        debt.setId(5L);
        debt.setSale(sale);
        debt.setCustomer(customer);
        debt.setAmountOwed(new BigDecimal("100.00"));

        thisReceipt = payment(50L, "RCV-20261205-0002", "30.00", DocumentStatus.POSTED);
        thisReceipt.setCustomer(customer);
        thisAllocation = allocation(20L, thisReceipt, "30.00");
        lenient().when(paymentRepository.findById(50L)).thenReturn(Optional.of(thisReceipt));
        lenient().when(allocationRepository.findByPaymentId(50L)).thenReturn(List.of(thisAllocation));
        lenient().when(lineRepository.findByPaymentId(50L)).thenReturn(List.of());
    }

    @Test
    void aFirstPaymentShowsNothingPaidBefore() {
        when(allocationRepository.findByDebtIdOrderByIdAsc(5L)).thenReturn(List.of(thisAllocation));

        ReceiptDetailDTO detail = service.detail(50L);

        ReceiptDetailDTO.Invoice invoice = detail.invoices().get(0);
        assertThat(detail.customerName()).isEqualTo("Anna");
        assertThat(invoice.paidBefore()).isEqualByComparingTo("0");
        assertThat(invoice.paidNow()).isEqualByComparingTo("30.00");
        assertThat(invoice.remainingAfter()).isEqualByComparingTo("70.00");
        assertThat(invoice.earlierReceipts()).isEmpty();
        assertThat(detail.remainingAfter()).isEqualByComparingTo("70.00");
    }

    @Test
    void aLaterPaymentShowsWhatEarlierReceiptsPaid() {
        PaymentAllocation earlier = allocation(10L, payment(40L, "RCV-20261203-0001", "40.00", DocumentStatus.POSTED), "40.00");
        PaymentAllocation later = allocation(30L, payment(60L, "RCV-20261210-0001", "10.00", DocumentStatus.POSTED), "10.00");
        when(allocationRepository.findByDebtIdOrderByIdAsc(5L)).thenReturn(List.of(earlier, thisAllocation, later));

        ReceiptDetailDTO.Invoice invoice = service.detail(50L).invoices().get(0);

        assertThat(invoice.paidBefore()).isEqualByComparingTo("40.00");
        assertThat(invoice.remainingAfter()).isEqualByComparingTo("30.00");   // 100 - 40 - 30; the later 10 is not counted
        assertThat(invoice.earlierReceipts()).containsExactly("RCV-20261203-0001");
    }

    @Test
    void aVoidedEarlierReceiptDoesNotCount() {
        PaymentAllocation voided = allocation(10L, payment(40L, "RCV-20261203-0001", "40.00", DocumentStatus.REVERSED), "40.00");
        when(allocationRepository.findByDebtIdOrderByIdAsc(5L)).thenReturn(List.of(voided, thisAllocation));

        ReceiptDetailDTO.Invoice invoice = service.detail(50L).invoices().get(0);

        assertThat(invoice.paidBefore()).isEqualByComparingTo("0");
        assertThat(invoice.earlierReceipts()).isEmpty();
    }

    @Test
    void everyMethodShowsItsAccountAndChequeDetails() {
        when(allocationRepository.findByDebtIdOrderByIdAsc(5L)).thenReturn(List.of(thisAllocation));
        PaymentAccount account = new PaymentAccount();
        account.setName("BCA main");
        account.setBankName("BCA");
        account.setAccountNumber("123456");
        PaymentMethod transfer = new PaymentMethod();
        transfer.setName("Bank transfer");
        PaymentMethod cheque = new PaymentMethod();
        cheque.setName("Cheque");
        PaymentLine first = new PaymentLine();
        first.setMethod(transfer);
        first.setAccount(account);
        first.setAmount(new BigDecimal("20.00"));
        first.setReference("TRX-1");
        PaymentLine second = new PaymentLine();
        second.setMethod(cheque);
        second.setAmount(new BigDecimal("10.00"));
        second.setChequeNumber("CH-9");
        second.setChequeDueDate(LocalDate.of(2026, 12, 20));
        when(lineRepository.findByPaymentId(50L)).thenReturn(List.of(first, second));

        List<ReceiptDetailDTO.Method> methods = service.detail(50L).methods();

        assertThat(methods).hasSize(2);
        assertThat(methods.get(0).account()).isEqualTo("BCA main");
        assertThat(methods.get(0).accountNumber()).isEqualTo("123456");
        assertThat(methods.get(0).reference()).isEqualTo("TRX-1");
        assertThat(methods.get(1).account()).isNull();
        assertThat(methods.get(1).chequeNumber()).isEqualTo("CH-9");
        assertThat(methods.get(1).chequeDueDate()).isEqualTo(LocalDate.of(2026, 12, 20));
    }

    @Test
    void anUnknownReceiptIsRefused() {
        assertThatThrownBy(() -> service.detail(999L))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("not found");
    }

    private Payment payment(Long id, String number, String amount, DocumentStatus status) {
        Payment payment = new Payment();
        payment.setId(id);
        payment.setReceiptNumber(number);
        payment.setAmount(new BigDecimal(amount));
        payment.setStatus(status);
        payment.setPaidAt(LocalDateTime.of(2026, 12, 5, 10, 0));
        payment.setCreatedBy("admin");
        return payment;
    }

    private PaymentAllocation allocation(Long id, Payment payment, String amount) {
        PaymentAllocation allocation = new PaymentAllocation();
        allocation.setId(id);
        allocation.setPayment(payment);
        allocation.setDebt(debt);
        allocation.setAmount(new BigDecimal(amount));
        return allocation;
    }
}