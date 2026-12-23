package com.vince.pos.payments.payables;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.partners.SupplierRepository;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.purchasing.Purchase;
import com.vince.pos.purchasing.PurchaseRepository;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PayableBalanceTest {

    @Mock PayableRepository payableRepository;
    @Mock PurchaseRepository purchaseRepository;
    @Mock SupplierRepository supplierRepository;
    @Mock AuditService auditService;
    @InjectMocks PayableService service;

    private Payable payable;

    @BeforeEach
    void setUp() {
        Purchase purchase = new Purchase();
        purchase.setId(7L);
        purchase.setStatus(DocumentStatus.POSTED);
        purchase.setSupplierInvoiceNumber("SI-100");

        payable = new Payable();
        payable.setId(11L);
        payable.setPurchase(purchase);
        payable.setAmountOwed(new BigDecimal("100.00"));
        payable.setAmountPaid(BigDecimal.ZERO);
        payable.setPaymentStatus(PaymentStatus.PENDING);
    }

    @Test
    void aPartPaymentMakesItPartialAndIsAudited() {
        service.applyPayment(payable, new BigDecimal("40.00"), "PAY-20261223-0001");

        assertThat(payable.getAmountPaid()).isEqualByComparingTo("40.00");
        assertThat(payable.getPaymentStatus()).isEqualTo(PaymentStatus.PARTIAL);
        verify(payableRepository).save(payable);
        verify(auditService).record(eq(AuditAction.SUPPLIER_PAYMENT_MADE), eq("Payable"), eq(11L),
                isNull(), contains("PAY-20261223-0001"));
    }

    @Test
    void payingTheRestSettlesIt() {
        payable.setAmountPaid(new BigDecimal("40.00"));
        payable.setPaymentStatus(PaymentStatus.PARTIAL);

        service.applyPayment(payable, new BigDecimal("60.00"), "PAY-20261223-0002");

        assertThat(payable.getPaymentStatus()).isEqualTo(PaymentStatus.SETTLED);
    }

    @Test
    void payingMoreThanIsLeftIsRefused() {
        payable.setAmountPaid(new BigDecimal("40.00"));

        assertThatThrownBy(() -> service.checkPayable(payable, new BigDecimal("60.01")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("more than the remaining balance on purchase SI-100");
    }

    @Test
    void aReversedPurchaseCannotBePaid() {
        payable.getPurchase().setStatus(DocumentStatus.REVERSED);

        assertThatThrownBy(() -> service.checkPayable(payable, new BigDecimal("10.00")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("was reversed");
    }

    @Test
    void undoingAPaymentReopensIt() {
        payable.setAmountPaid(new BigDecimal("100.00"));
        payable.setPaymentStatus(PaymentStatus.SETTLED);

        service.undoPayment(payable, new BigDecimal("60.00"), "PAY-20261223-0002");
        assertThat(payable.getAmountPaid()).isEqualByComparingTo("40.00");
        assertThat(payable.getPaymentStatus()).isEqualTo(PaymentStatus.PARTIAL);

        service.undoPayment(payable, new BigDecimal("40.00"), "PAY-20261223-0001");
        assertThat(payable.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void undoingMoreThanWasPaidIsRefused() {
        payable.setAmountPaid(new BigDecimal("30.00"));

        assertThatThrownBy(() -> service.undoPayment(payable, new BigDecimal("50.00"), "PAY-X"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("less paid");
    }
}