package com.vince.pos.payments.payables;

import com.vince.pos.partners.SupplierRepository;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.purchasing.PurchaseRepository;
import com.vince.pos.purchasing.PurchaseTotalChanged;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayableTotalChangeTest {

    @Mock PayableRepository payableRepository;
    @Mock PurchaseRepository purchaseRepository;
    @Mock SupplierRepository supplierRepository;
    @InjectMocks PayableService service;

    private Payable payable(String owed, String paid, PaymentStatus status) {
        Payable p = new Payable();
        p.setAmountOwed(new BigDecimal(owed));
        p.setAmountPaid(new BigDecimal(paid));
        p.setPaymentStatus(status);
        return p;
    }

    @Test
    void aPurchaseWithNoPayableIsLeftAlone() {
        when(payableRepository.findByPurchaseId(7L)).thenReturn(Optional.empty());

        assertThatCode(() -> service.onPurchaseTotalChanged(new PurchaseTotalChanged(7L, new BigDecimal("50.00"))))
                .doesNotThrowAnyException();
        verify(payableRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void anUnpaidPayableFollowsTheNewTotal() {
        Payable p = payable("100.00", "0.00", PaymentStatus.PENDING);
        when(payableRepository.findByPurchaseId(7L)).thenReturn(Optional.of(p));

        service.onPurchaseTotalChanged(new PurchaseTotalChanged(7L, new BigDecimal("120.00")));

        assertThat(p.getAmountOwed()).isEqualByComparingTo("120.00");
        assertThat(p.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(payableRepository).save(p);
    }

    @Test
    void aPartlyPaidPayableStaysPartialWhenTheTotalGoesUp() {
        Payable p = payable("100.00", "40.00", PaymentStatus.PARTIAL);
        when(payableRepository.findByPurchaseId(7L)).thenReturn(Optional.of(p));

        service.onPurchaseTotalChanged(new PurchaseTotalChanged(7L, new BigDecimal("130.00")));

        assertThat(p.getAmountOwed()).isEqualByComparingTo("130.00");
        assertThat(p.getPaymentStatus()).isEqualTo(PaymentStatus.PARTIAL);
    }

    @Test
    void aTotalThatMatchesWhatWasPaidSettlesIt() {
        Payable p = payable("100.00", "80.00", PaymentStatus.PARTIAL);
        when(payableRepository.findByPurchaseId(7L)).thenReturn(Optional.of(p));

        service.onPurchaseTotalChanged(new PurchaseTotalChanged(7L, new BigDecimal("80.00")));

        assertThat(p.getPaymentStatus()).isEqualTo(PaymentStatus.SETTLED);
    }

    @Test
    void aTotalBelowWhatWasAlreadyPaidIsRefused() {
        Payable p = payable("100.00", "80.00", PaymentStatus.PARTIAL);
        when(payableRepository.findByPurchaseId(7L)).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> service.onPurchaseTotalChanged(new PurchaseTotalChanged(7L, new BigDecimal("70.00"))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("already been paid");
        assertThat(p.getAmountOwed()).isEqualByComparingTo("100.00");
    }
}