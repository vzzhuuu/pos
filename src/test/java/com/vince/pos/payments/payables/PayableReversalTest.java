package com.vince.pos.payments.payables;

import com.vince.pos.purchasing.PurchaseReversed;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.vince.pos.partners.SupplierRepository;
import com.vince.pos.purchasing.PurchaseRepository;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayableReversalTest {

    @Mock PayableRepository payableRepository;
    @Mock PurchaseRepository purchaseRepository;
    @Mock SupplierRepository supplierRepository;
    @InjectMocks PayableService service;

    private Payable payable(String paid) {
        Payable p = new Payable();
        p.setAmountOwed(new BigDecimal("100.00"));
        p.setAmountPaid(new BigDecimal(paid));
        return p;
    }

    @Test
    void aPurchaseWithNoPayableCanBeReversed() {
        when(payableRepository.findByPurchaseId(7L)).thenReturn(Optional.empty());

        assertThatCode(() -> service.onPurchaseReversed(new PurchaseReversed(7L))).doesNotThrowAnyException();
    }

    @Test
    void aPayableNothingHasBeenPaidOnDoesNotBlockReversal() {
        when(payableRepository.findByPurchaseId(7L)).thenReturn(Optional.of(payable("0.00")));

        assertThatCode(() -> service.onPurchaseReversed(new PurchaseReversed(7L))).doesNotThrowAnyException();
    }

    @Test
    void aPayableWithMoneyAlreadyPaidBlocksReversal() {
        when(payableRepository.findByPurchaseId(7L)).thenReturn(Optional.of(payable("40.00")));

        assertThatThrownBy(() -> service.onPurchaseReversed(new PurchaseReversed(7L)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("already been paid");
    }
}