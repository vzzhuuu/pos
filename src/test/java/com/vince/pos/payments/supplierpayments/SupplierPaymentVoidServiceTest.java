package com.vince.pos.payments.supplierpayments;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.identity.User;
import com.vince.pos.partners.Supplier;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.payments.SupplierPaymentVoided;
import com.vince.pos.payments.payables.Payable;
import com.vince.pos.payments.payables.PayableService;
import com.vince.pos.purchasing.Purchase;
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
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplierPaymentVoidServiceTest {

    @Mock SupplierPaymentRepository paymentRepository;
    @Mock SupplierPaymentAllocationRepository allocationRepository;
    @Mock PayableService payableService;
    @Mock AuditService auditService;
    @Mock CurrentUserService currentUserService;
    @Mock ApplicationEventPublisher events;
    @InjectMocks SupplierPaymentVoidService service;

    private SupplierPayment payment;

    private Payable payable(long id, String owed, String paid) {
        Purchase purchase = new Purchase();
        purchase.setId(id + 100);
        Payable p = new Payable();
        p.setId(id);
        p.setPurchase(purchase);
        p.setAmountOwed(new BigDecimal(owed));
        p.setAmountPaid(new BigDecimal(paid));
        p.setPaymentStatus(PaymentStatus.PARTIAL);
        return p;
    }

    @BeforeEach
    void setUp() {
        payment = new SupplierPayment();
        payment.setId(99L);
        payment.setPaymentNumber("PAY-20261223-0001");
        payment.setSupplier(new Supplier(3L, "Fresh Wholesale", "1", "x"));
        payment.setAmount(new BigDecimal("150.00"));
        payment.setStatus(DocumentStatus.POSTED);
    }

    @Test
    void voidingKeepsThePaymentReopensItsInvoicesAndAnnouncesIt() {
        Payable a = payable(1L, "100.00", "0.00");
        Payable b = payable(2L, "100.00", "50.00");
        User user = new User();
        user.setUsername("owner1");
        when(paymentRepository.findById(99L)).thenReturn(Optional.of(payment));
        when(allocationRepository.findByPaymentId(99L)).thenReturn(List.of(
                new SupplierPaymentAllocation(null, payment, a, new BigDecimal("100.00")),
                new SupplierPaymentAllocation(null, payment, b, new BigDecimal("50.00"))));
        when(currentUserService.require()).thenReturn(user);

        SupplierPaymentResult result = service.voidPayment(99L, "  paid the wrong supplier ");

        assertThat(payment.getStatus()).isEqualTo(DocumentStatus.REVERSED);
        assertThat(payment.getReverseReason()).isEqualTo("paid the wrong supplier");
        assertThat(payment.getReversedBy()).isEqualTo("owner1");
        assertThat(payment.getReversedAt()).isNotNull();
        verify(paymentRepository).save(payment);

        verify(payableService).undoPayment(a, new BigDecimal("100.00"), "PAY-20261223-0001");
        verify(payableService).undoPayment(b, new BigDecimal("50.00"), "PAY-20261223-0001");
        verify(auditService).record(eq(AuditAction.SUPPLIER_PAYMENT_VOIDED), eq("SupplierPayment"), eq(99L),
                eq("paid the wrong supplier"), contains("PAY-20261223-0001"));

        ArgumentCaptor<SupplierPaymentVoided> event = ArgumentCaptor.forClass(SupplierPaymentVoided.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().paymentNumber()).isEqualTo("PAY-20261223-0001");
        assertThat(event.getValue().supplierId()).isEqualTo(3L);
        assertThat(event.getValue().amount()).isEqualByComparingTo("150.00");

        assertThat(result.paymentNumber()).isEqualTo("PAY-20261223-0001");
        assertThat(result.invoices()).hasSize(2);
    }

    @Test
    void aReasonIsRequiredAndMustNotBeTooLong() {
        assertThatThrownBy(() -> service.voidPayment(99L, "  "))
                .isInstanceOf(ValidationException.class).hasMessageContaining("reason");
        assertThatThrownBy(() -> service.voidPayment(99L, "x".repeat(256)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("too long");
        verify(payableService, never()).undoPayment(any(), any(), any());
    }

    @Test
    void aPaymentAlreadyVoidedCannotBeVoidedAgain() {
        payment.setStatus(DocumentStatus.REVERSED);
        when(paymentRepository.findById(99L)).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> service.voidPayment(99L, "again"))
                .isInstanceOf(ValidationException.class).hasMessageContaining("already voided");
        verify(payableService, never()).undoPayment(any(), any(), any());
    }

    @Test
    void aPaymentThatDoesNotExistIsRefused() {
        when(paymentRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.voidPayment(404L, "why"))
                .isInstanceOf(ValidationException.class).hasMessageContaining("not found");
    }
}