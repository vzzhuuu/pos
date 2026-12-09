package com.vince.pos.sales;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.payments.Debt;
import com.vince.pos.payments.DebtRepository;
import com.vince.pos.payments.DebtService;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class DebtServiceTest {

    @Mock private DebtRepository debtRepository;
    @Mock private SaleRepository saleRepository;
    @Mock private AuditService auditService;

    @InjectMocks private DebtService debtService;

    private Sale sale;
    private Debt debt;

    @BeforeEach
    void setUp() {
        sale = new Sale();
        sale.setId(100L);
        sale.setSaleCode("20261121-0001");
        sale.setPaymentStatus(PaymentStatus.PENDING);

        debt = new Debt();
        debt.setId(5L);
        debt.setSale(sale);
        debt.setAmountOwed(new BigDecimal("50.00"));
        debt.setAmountPaid(BigDecimal.ZERO);
        debt.setPaymentStatus(PaymentStatus.PENDING);
        lenient().when(debtRepository.findById(5L)).thenReturn(Optional.of(debt));
    }

    @Test
    void aPartialPaymentReducesTheBalanceAndLeavesTheSaleOpen() {
        debtService.recordPayment(5L, new BigDecimal("20.00"));

        assertThat(debt.getAmountPaid()).isEqualByComparingTo("20.00");
        assertThat(debt.getPaymentStatus()).isEqualTo(PaymentStatus.PARTIAL);
        assertThat(sale.getPaymentStatus()).isEqualTo(PaymentStatus.PARTIAL);
        verify(saleRepository).save(sale);
        verify(auditService).record(eq(AuditAction.DEBT_PAYMENT), eq("Debt"), eq(5L), isNull(), anyString());
    }

    @Test
    void theFinalPaymentSettlesBothTheDebtAndTheSale() {
        debt.setAmountPaid(new BigDecimal("20.00"));

        debtService.recordPayment(5L, new BigDecimal("30.00"));

        assertThat(debt.getAmountPaid()).isEqualByComparingTo("50.00");
        assertThat(debt.getPaymentStatus()).isEqualTo(PaymentStatus.SETTLED);
        assertThat(sale.getPaymentStatus()).isEqualTo(PaymentStatus.SETTLED);
        verify(saleRepository).save(sale);
    }

    @Test
    void payingMoreThanIsOwedIsRejected() {
        assertThatThrownBy(() -> debtService.recordPayment(5L, new BigDecimal("50.01")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("more than");

        assertThat(debt.getAmountPaid()).isEqualByComparingTo("0.00");
    }

    @Test
    void zeroOrNegativePaymentsAreRejected() {
        assertThatThrownBy(() -> debtService.recordPayment(5L, BigDecimal.ZERO))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> debtService.recordPayment(5L, new BigDecimal("-5.00")))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void nothingCanBePaidOnAReversedSale() {
        sale.setStatus(DocumentStatus.REVERSED);

        assertThatThrownBy(() -> debtService.recordPayment(5L, new BigDecimal("10.00")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("reversed");

        assertThat(debt.getAmountPaid()).isEqualByComparingTo("0.00");
    }
}