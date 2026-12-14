package com.vince.pos.payments.receipts;

import com.vince.pos.payments.debts.Debt;
import com.vince.pos.payments.debts.DebtPaymentRequestDTO;
import com.vince.pos.payments.debts.DebtPaymentResult;
import com.vince.pos.payments.debts.DebtRepository;
import com.vince.pos.payments.debts.DebtService;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PayOneDebtTest {

    @Mock private DebtRepository debtRepository;
    @Mock private DebtService debtService;
    @Mock private PaymentService paymentService;
    @Mock private PaymentRepository paymentRepository;
    @Mock private PaymentAllocationRepository allocationRepository;
    @Mock private PaymentLineRepository lineRepository;
    @Mock private CustomerCreditRepository creditRepository;

    @InjectMocks private ReceiptService receiptService;

    private Debt debt;

    @BeforeEach
    void setUp() {
        debt = new Debt();
        debt.setId(5L);
        Payment receipt = new Payment();
        receipt.setReceiptNumber("RCV-1");
        lenient().when(debtService.getById(5L)).thenReturn(debt);
        lenient().when(paymentService.recordForDebt(any(Debt.class), any(BigDecimal.class),
                any(DebtPaymentRequestDTO.class))).thenReturn(receipt);
    }

    @Test
    void payingADebtChecksThenIssuesTheReceiptThenAppliesThePayment() {
        DebtPaymentResult result = receiptService.payDebt(5L, pay("20.00"));

        assertThat(result.receiptNumber()).isEqualTo("RCV-1");
        InOrder order = inOrder(debtService, paymentService);
        order.verify(debtService).checkPayable(eq(debt), any(BigDecimal.class));
        order.verify(paymentService).recordForDebt(eq(debt), any(BigDecimal.class), any(DebtPaymentRequestDTO.class));
        order.verify(debtService).applyPayment(eq(debt), any(BigDecimal.class), eq("RCV-1"));
    }

    @Test
    void zeroOrNegativePaymentsAreRejected() {
        assertThatThrownBy(() -> receiptService.payDebt(5L, pay("0")))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> receiptService.payDebt(5L, pay("-5.00")))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void aRefusedPaymentIssuesNoReceipt() {
        doThrow(new ValidationException("more than the balance"))
                .when(debtService).checkPayable(any(Debt.class), any(BigDecimal.class));

        assertThatThrownBy(() -> receiptService.payDebt(5L, pay("999.00")))
                .isInstanceOf(ValidationException.class);

        verify(paymentService, never()).recordForDebt(any(), any(), any());
    }

    private DebtPaymentRequestDTO pay(String amount) {
        DebtPaymentRequestDTO request = new DebtPaymentRequestDTO();
        request.setAmount(new BigDecimal(amount));
        return request;
    }
}