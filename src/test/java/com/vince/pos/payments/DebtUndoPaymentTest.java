package com.vince.pos.payments;

import com.vince.pos.audit.AuditService;
import com.vince.pos.payments.debts.Debt;
import com.vince.pos.payments.debts.DebtRepository;
import com.vince.pos.payments.debts.DebtService;
import com.vince.pos.payments.receipts.PaymentService;
import com.vince.pos.sales.Sale;
import com.vince.pos.sales.SaleRepository;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class DebtUndoPaymentTest {

    @Mock private DebtRepository debtRepository;
    @Mock private SaleRepository saleRepository;
    @Mock private AuditService auditService;
    @Mock private PaymentService paymentService;

    @InjectMocks private DebtService debtService;

    @Test
    void takingBackPartOfWhatWasPaidLeavesTheDebtPartlyPaid() {
        Debt debt = debt("100.00", "100.00", PaymentStatus.SETTLED);

        debtService.undoPayment(debt, new BigDecimal("40.00"), "RCV-1");

        assertThat(debt.getAmountPaid()).isEqualByComparingTo("60.00");
        assertThat(debt.getPaymentStatus()).isEqualTo(PaymentStatus.PARTIAL);
        assertThat(debt.getSale().getPaymentStatus()).isEqualTo(PaymentStatus.PARTIAL);
        verify(debtRepository).save(debt);
        verify(saleRepository).save(debt.getSale());
    }

    @Test
    void takingBackEverythingReopensTheDebtAsUnpaid() {
        Debt debt = debt("100.00", "40.00", PaymentStatus.PARTIAL);

        debtService.undoPayment(debt, new BigDecimal("40.00"), "RCV-1");

        assertThat(debt.getAmountPaid()).isEqualByComparingTo("0.00");
        assertThat(debt.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(debt.getSale().getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void youCannotTakeBackMoreThanWasPaid() {
        Debt debt = debt("100.00", "30.00", PaymentStatus.PARTIAL);

        assertThatThrownBy(() -> debtService.undoPayment(debt, new BigDecimal("50.00"), "RCV-1"))
                .isInstanceOf(ValidationException.class);

        assertThat(debt.getAmountPaid()).isEqualByComparingTo("30.00");
        verify(debtRepository, never()).save(debt);
    }

    private Debt debt(String owed, String paid, PaymentStatus status) {
        Sale sale = new Sale();
        sale.setSaleCode("SALE-1");
        sale.setPaymentStatus(status);
        Debt debt = new Debt();
        debt.setId(1L);
        debt.setSale(sale);
        debt.setAmountOwed(new BigDecimal(owed));
        debt.setAmountPaid(new BigDecimal(paid));
        debt.setPaymentStatus(status);
        return debt;
    }
}