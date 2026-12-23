package com.vince.pos.payments.payables;

import com.vince.pos.partners.SupplierRepository;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.purchasing.Purchase;
import com.vince.pos.purchasing.PurchaseRepository;
import com.vince.pos.shared.DocumentStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayableOpenInvoicesTest {

    @Mock PayableRepository payableRepository;
    @Mock PurchaseRepository purchaseRepository;
    @Mock SupplierRepository supplierRepository;
    @InjectMocks PayableService service;

    @Test
    void anOpenInvoiceShowsWhatIsLeftAndTheSuppliersOwnInvoiceNumber() {
        Purchase purchase = new Purchase();
        purchase.setId(7L);
        purchase.setSupplierInvoiceNumber("SI-100");
        purchase.setDate(LocalDateTime.of(2026, 12, 1, 9, 0));

        Payable payable = new Payable();
        payable.setId(11L);
        payable.setPurchase(purchase);
        payable.setAmountOwed(new BigDecimal("100.00"));
        payable.setAmountPaid(new BigDecimal("40.00"));
        payable.setDueDate(LocalDateTime.of(2026, 12, 31, 9, 0));
        payable.setPaymentStatus(PaymentStatus.PARTIAL);
        when(payableRepository.findOpenForSupplier(3L, PaymentStatus.SETTLED, DocumentStatus.POSTED))
                .thenReturn(List.of(payable));

        List<OpenPayableDTO> result = service.openPayables(3L);

        assertThat(result).hasSize(1);
        OpenPayableDTO dto = result.get(0);
        assertThat(dto.payableId()).isEqualTo(11L);
        assertThat(dto.purchaseId()).isEqualTo(7L);
        assertThat(dto.supplierInvoiceNumber()).isEqualTo("SI-100");
        assertThat(dto.remaining()).isEqualByComparingTo("60.00");
        assertThat(dto.status()).isEqualTo("PARTIAL");
    }
}