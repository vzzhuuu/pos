package com.vince.pos.payments.payables;

import com.vince.pos.partners.Supplier;
import com.vince.pos.partners.SupplierRepository;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.payments.PaymentTerm;
import com.vince.pos.purchasing.Purchase;
import com.vince.pos.purchasing.PurchasePosted;
import com.vince.pos.purchasing.PurchaseRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayableServiceTest {

    @Mock private PayableRepository payableRepository;
    @Mock private PurchaseRepository purchaseRepository;
    @Mock private SupplierRepository supplierRepository;

    @InjectMocks private PayableService service;

    private final LocalDateTime date = LocalDateTime.of(2026, 12, 1, 9, 0);

    @Test
    void aPurchasePaidAtDeliveryOwesNothing() {
        service.onPurchasePosted(new PurchasePosted(5L, 9L, new BigDecimal("60.00"), PaymentTerm.COD, date));

        verify(payableRepository, never()).save(any(Payable.class));
    }

    @Test
    void aPurchaseOnCreditBecomesAPayableDueAfterItsTerm() {
        when(purchaseRepository.getReferenceById(5L)).thenReturn(new Purchase());
        when(supplierRepository.getReferenceById(9L)).thenReturn(new Supplier());

        service.onPurchasePosted(new PurchasePosted(5L, 9L, new BigDecimal("60.00"), PaymentTerm.MONTHLY, date));

        ArgumentCaptor<Payable> captor = ArgumentCaptor.forClass(Payable.class);
        verify(payableRepository).save(captor.capture());
        Payable payable = captor.getValue();
        assertThat(payable.getAmountOwed()).isEqualByComparingTo("60.00");
        assertThat(payable.getAmountPaid()).isEqualByComparingTo("0");
        assertThat(payable.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(payable.getDueDate()).isEqualTo(date.plusDays(30));
    }

    @Test
    void aZeroValuePurchaseOnCreditIsAlreadySettled() {
        when(purchaseRepository.getReferenceById(5L)).thenReturn(new Purchase());
        when(supplierRepository.getReferenceById(9L)).thenReturn(new Supplier());

        service.onPurchasePosted(new PurchasePosted(5L, 9L, BigDecimal.ZERO, PaymentTerm.WEEKLY, date));

        ArgumentCaptor<Payable> captor = ArgumentCaptor.forClass(Payable.class);
        verify(payableRepository).save(captor.capture());
        assertThat(captor.getValue().getPaymentStatus()).isEqualTo(PaymentStatus.SETTLED);
    }

    @Test
    void nothingIsOwedWhenThereIsNoSupplier() {
        service.onPurchasePosted(new PurchasePosted(5L, null, new BigDecimal("60.00"), PaymentTerm.WEEKLY, date));

        verify(payableRepository, never()).save(any(Payable.class));
    }
}