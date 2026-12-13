package com.vince.pos.payments.receipts;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.identity.User;
import com.vince.pos.partners.Customer;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.payments.PaymentVoided;
import com.vince.pos.payments.debts.Debt;
import com.vince.pos.payments.debts.DebtService;
import com.vince.pos.sales.Sale;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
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
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReceiptVoidServiceTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private PaymentAllocationRepository allocationRepository;
    @Mock private CustomerCreditRepository creditRepository;
    @Mock private DebtService debtService;
    @Mock private AuditService auditService;
    @Mock private CurrentUserService currentUserService;
    @Mock private ApplicationEventPublisher events;

    @InjectMocks private ReceiptVoidService service;

    private Payment payment;
    private Debt first;
    private Debt second;

    @BeforeEach
    void setUp() {
        Customer customer = new Customer();
        customer.setId(7L);
        payment = new Payment();
        payment.setId(50L);
        payment.setReceiptNumber("RCV-20261213-0001");
        payment.setCustomer(customer);
        payment.setAmount(new BigDecimal("150.00"));
        first = debt(1L);
        second = debt(2L);
        lenient().when(paymentRepository.findById(50L)).thenReturn(Optional.of(payment));
        lenient().when(allocationRepository.findByPaymentId(50L)).thenReturn(List.of(
                allocation(first, "100.00"), allocation(second, "50.00")));
        lenient().when(creditRepository.findByPaymentId(50L)).thenReturn(List.of());

        User user = new User();
        user.setUsername("manager");
        lenient().when(currentUserService.require()).thenReturn(user);
    }

    @Test
    void voidingKeepsTheReceiptAndPutsTheMoneyBackOnEachInvoice() {
        VoidReceiptResult result = service.voidReceipt(50L, "Typed the wrong amount");

        verify(debtService).undoPayment(eq(first), argThat100(), eq("RCV-20261213-0001"));
        verify(debtService).undoPayment(eq(second), any(BigDecimal.class), eq("RCV-20261213-0001"));
        assertThat(payment.getStatus()).isEqualTo(DocumentStatus.REVERSED);
        assertThat(payment.getReversedBy()).isEqualTo("manager");
        assertThat(payment.getReverseReason()).isEqualTo("Typed the wrong amount");
        assertThat(payment.getReversedAt()).isNotNull();
        verify(paymentRepository).save(payment);
        verify(auditService).record(eq(AuditAction.PAYMENT_VOIDED), eq("Payment"), eq(50L),
                eq("Typed the wrong amount"), anyString());
        assertThat(result.receiptNumber()).isEqualTo("RCV-20261213-0001");
        assertThat(result.invoices()).hasSize(2);
    }

    @Test
    void voidingAnnouncesItSoAccountingCanReverseItsEntries() {
        service.voidReceipt(50L, "Wrong customer");

        ArgumentCaptor<PaymentVoided> event = ArgumentCaptor.forClass(PaymentVoided.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().receiptNumber()).isEqualTo("RCV-20261213-0001");
        assertThat(event.getValue().customerId()).isEqualTo(7L);
        assertThat(event.getValue().amount()).isEqualByComparingTo("150.00");
    }

    @Test
    void aReasonIsRequired() {
        assertThatThrownBy(() -> service.voidReceipt(50L, "  "))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("reason");

        verify(debtService, never()).undoPayment(any(), any(), anyString());
    }

    @Test
    void aReceiptCannotBeVoidedTwice() {
        payment.setStatus(DocumentStatus.REVERSED);

        assertThatThrownBy(() -> service.voidReceipt(50L, "Again"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("already voided");

        verify(debtService, never()).undoPayment(any(), any(), anyString());
    }

    @Test
    void anUnknownReceiptIsRefused() {
        assertThatThrownBy(() -> service.voidReceipt(999L, "Oops"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("not found");
    }

    @Test
    void anAdvanceFromTheReceiptGoesWithItWhenUnused() {
        CustomerCredit credit = credit("50.00", "0.00");
        when(creditRepository.findByPaymentId(50L)).thenReturn(List.of(credit));

        service.voidReceipt(50L, "Wrong amount");

        verify(creditRepository).deleteAll(List.of(credit));
    }

    @Test
    void aReceiptWhoseAdvanceWasAlreadyUsedCannotBeVoided() {
        when(creditRepository.findByPaymentId(50L)).thenReturn(List.of(credit("50.00", "10.00")));

        assertThatThrownBy(() -> service.voidReceipt(50L, "Wrong amount"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("already used");

        verify(debtService, never()).undoPayment(any(), any(), anyString());
        verify(creditRepository, never()).deleteAll(anyList());
    }

    private static BigDecimal argThat100() {
        return org.mockito.ArgumentMatchers.argThat(a -> a != null && a.compareTo(new BigDecimal("100.00")) == 0);
    }

    private Debt debt(Long id) {
        Sale sale = new Sale();
        sale.setSaleCode("SALE-" + id);
        Debt debt = new Debt();
        debt.setId(id);
        debt.setSale(sale);
        debt.setAmountOwed(new BigDecimal("100.00"));
        debt.setAmountPaid(new BigDecimal("100.00"));
        debt.setPaymentStatus(PaymentStatus.SETTLED);
        return debt;
    }

    private PaymentAllocation allocation(Debt debt, String amount) {
        PaymentAllocation allocation = new PaymentAllocation();
        allocation.setPayment(payment);
        allocation.setDebt(debt);
        allocation.setAmount(new BigDecimal(amount));
        return allocation;
    }

    private CustomerCredit credit(String amount, String used) {
        CustomerCredit credit = new CustomerCredit();
        credit.setAmount(new BigDecimal(amount));
        credit.setUsed(new BigDecimal(used));
        return credit;
    }
}
