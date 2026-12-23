package com.vince.pos.payments.payables;

import com.vince.pos.partners.Supplier;
import com.vince.pos.partners.SupplierRepository;
import com.vince.pos.purchasing.PurchaseRepository;
import com.vince.pos.purchasing.PurchaseSupplierChanged;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayableSupplierChangeTest {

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
    void aPurchaseWithNoPayableIsLeftAlone() {
        when(payableRepository.findByPurchaseId(7L)).thenReturn(Optional.empty());

        assertThatCode(() -> service.onPurchaseSupplierChanged(new PurchaseSupplierChanged(7L, 2L)))
                .doesNotThrowAnyException();
    }

    @Test
    void anUnpaidPayableMovesToTheNewSupplier() {
        Payable p = payable("0.00");
        Supplier newSupplier = new Supplier();
        newSupplier.setId(2L);
        when(payableRepository.findByPurchaseId(7L)).thenReturn(Optional.of(p));
        when(supplierRepository.getReferenceById(2L)).thenReturn(newSupplier);

        service.onPurchaseSupplierChanged(new PurchaseSupplierChanged(7L, 2L));

        assertThat(p.getSupplier()).isSameAs(newSupplier);
        verify(payableRepository).save(p);
    }

    @Test
    void aPayableWithMoneyAlreadyPaidCannotChangeSupplier() {
        when(payableRepository.findByPurchaseId(7L)).thenReturn(Optional.of(payable("40.00")));

        assertThatThrownBy(() -> service.onPurchaseSupplierChanged(new PurchaseSupplierChanged(7L, 2L)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("already been paid");
    }
}