package com.vince.pos.payments;

import com.vince.pos.payments.accounts.PaymentAccount;
import com.vince.pos.payments.accounts.PaymentMethod;
import com.vince.pos.payments.debts.DebtRepository;
import com.vince.pos.payments.debts.DebtService;
import com.vince.pos.payments.receipts.*;
import com.vince.pos.shared.DocumentStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DebtReceiptsTest {

    @Mock private DebtRepository debtRepository;
    @Mock private DebtService debtService;
    @Mock private PaymentService paymentService;
    @Mock private PaymentRepository paymentRepository;
    @Mock private PaymentAllocationRepository allocationRepository;
    @Mock private PaymentLineRepository lineRepository;

    @InjectMocks private ReceiptService receiptService;

    @Test
    void listsEachReceiptThatPaidTheDebtOldestFirstWithItsMethods() {
        Payment first = payment(10L, "RCV-20261101-0001", "300000", DocumentStatus.POSTED);
        Payment second = payment(11L, "RCV-20261105-0001", "500000", DocumentStatus.POSTED);
        when(allocationRepository.findByDebtIdOrderByIdAsc(1L)).thenReturn(List.of(
                allocation(first, "100000"), allocation(second, "50000")));
        when(lineRepository.findByPaymentId(10L)).thenReturn(List.of(line("Cash", null, null, null, null)));
        when(lineRepository.findByPaymentId(11L)).thenReturn(List.of(
                line("Bank transfer", "BCA main", "TRX-77", null, null),
                line("Cash", null, null, null, null)));

        List<DebtReceiptDTO> result = receiptService.receiptsForDebt(1L);

        assertThat(result).extracting(DebtReceiptDTO::receiptNumber)
                .containsExactly("RCV-20261101-0001", "RCV-20261105-0001");
        assertThat(result.get(1).amount()).isEqualByComparingTo("50000");
        assertThat(result.get(1).receiptTotal()).isEqualByComparingTo("500000");
        assertThat(result.get(0).methods()).containsExactly("Cash");
        assertThat(result.get(1).methods()).containsExactly("Bank transfer to BCA main (ref TRX-77)", "Cash");
    }

    @Test
    void describesAChequeWithItsNumberAndDueDate() {
        Payment payment = payment(10L, "RCV-20261101-0001", "100000", DocumentStatus.POSTED);
        when(allocationRepository.findByDebtIdOrderByIdAsc(1L)).thenReturn(List.of(allocation(payment, "100000")));
        when(lineRepository.findByPaymentId(10L)).thenReturn(List.of(
                line("Cheque", "BCA main", null, "CH-123", LocalDate.of(2026, 12, 20))));

        List<DebtReceiptDTO> result = receiptService.receiptsForDebt(1L);

        assertThat(result.get(0).methods()).containsExactly("Cheque to BCA main (no. CH-123, due 2026-12-20)");
    }

    @Test
    void aReversedReceiptStillShowsWithItsStatus() {
        Payment reversed = payment(10L, "RCV-20261101-0001", "100000", DocumentStatus.REVERSED);
        when(allocationRepository.findByDebtIdOrderByIdAsc(1L)).thenReturn(List.of(allocation(reversed, "100000")));
        when(lineRepository.findByPaymentId(10L)).thenReturn(List.of(line("Cash", null, null, null, null)));

        assertThat(receiptService.receiptsForDebt(1L).get(0).status()).isEqualTo("REVERSED");
    }

    @Test
    void aDebtNobodyPaidHasNoReceipts() {
        when(allocationRepository.findByDebtIdOrderByIdAsc(1L)).thenReturn(List.of());

        assertThat(receiptService.receiptsForDebt(1L)).isEmpty();
    }

    private static Payment payment(Long id, String number, String total, DocumentStatus status) {
        Payment payment = new Payment();
        payment.setId(id);
        payment.setReceiptNumber(number);
        payment.setAmount(new BigDecimal(total));
        payment.setPaidAt(LocalDateTime.of(2026, 11, 1, 10, 0));
        payment.setStatus(status);
        payment.setCreatedBy("admin");
        return payment;
    }

    private static PaymentAllocation allocation(Payment payment, String amount) {
        PaymentAllocation allocation = new PaymentAllocation();
        allocation.setPayment(payment);
        allocation.setAmount(new BigDecimal(amount));
        return allocation;
    }

    private static PaymentLine line(String method, String account, String reference,
                                    String chequeNumber, LocalDate chequeDue) {
        PaymentMethod paymentMethod = new PaymentMethod();
        paymentMethod.setName(method);
        PaymentLine line = new PaymentLine();
        line.setMethod(paymentMethod);
        if (account != null) {
            PaymentAccount paymentAccount = new PaymentAccount();
            paymentAccount.setName(account);
            line.setAccount(paymentAccount);
        }
        line.setReference(reference);
        line.setChequeNumber(chequeNumber);
        line.setChequeDueDate(chequeDue);
        return line;
    }
}