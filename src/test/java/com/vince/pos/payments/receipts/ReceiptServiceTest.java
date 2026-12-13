package com.vince.pos.payments.receipts;

import com.vince.pos.partners.Customer;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.payments.debts.Debt;
import com.vince.pos.payments.debts.DebtRepository;
import com.vince.pos.payments.debts.DebtService;
import com.vince.pos.sales.Sale;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReceiptServiceTest {

    @Mock private DebtRepository debtRepository;
    @Mock private DebtService debtService;
    @Mock private PaymentService paymentService;
    @Mock private PaymentRepository paymentRepository;
    @Mock private PaymentAllocationRepository allocationRepository;
    @Mock private CustomerCreditRepository creditRepository;
    @Captor private ArgumentCaptor<List<ReceiptAllocation>> allocations;

    @InjectMocks private ReceiptService receiptService;

    private Customer customer;
    private Debt older;
    private Debt newer;

    @BeforeEach
    void setUp() {
        customer = new Customer();
        customer.setId(7L);
        older = debt(1L, LocalDateTime.of(2026, 11, 1, 9, 0));
        newer = debt(2L, LocalDateTime.of(2026, 11, 20, 9, 0));
        lenient().when(debtRepository.findById(1L)).thenReturn(Optional.of(older));
        lenient().when(debtRepository.findById(2L)).thenReturn(Optional.of(newer));

        lenient().when(paymentService.buildLine(any(PaymentLineRequestDTO.class))).thenAnswer(call -> {
            PaymentLineRequestDTO dto = call.getArgument(0);
            PaymentLine line = new PaymentLine();
            line.setAmount(dto.amount());
            return line;
        });
        Payment receipt = new Payment();
        receipt.setId(50L);
        receipt.setReceiptNumber("RCV-20261211-0001");
        lenient().when(paymentService.createReceipt(any(), anyList(), anyList(), any(), any())).thenReturn(receipt);
    }

    @Test
    void oneAmountPaysTheOldestInvoiceFirst() {
        ReceiptResult result = receiptService.record(request(
                List.of(new ReceiptRequestDTO.Invoice(2L, null), new ReceiptRequestDTO.Invoice(1L, null)),
                "150.00"));

        verify(paymentService).createReceipt(any(), anyList(), allocations.capture(), any(), any());
        assertThat(allocations.getValue()).hasSize(2);
        assertThat(allocations.getValue().get(0).debt()).isSameAs(older);
        assertThat(allocations.getValue().get(0).amount()).isEqualByComparingTo("100.00");
        assertThat(allocations.getValue().get(1).debt()).isSameAs(newer);
        assertThat(allocations.getValue().get(1).amount()).isEqualByComparingTo("50.00");
        verify(debtService).applyPayment(eq(older), argThat(a -> a.compareTo(new BigDecimal("100.00")) == 0),
                eq("RCV-20261211-0001"));
        verify(debtService).applyPayment(eq(newer), argThat(a -> a.compareTo(new BigDecimal("50.00")) == 0),
                eq("RCV-20261211-0001"));
        assertThat(result.receiptNumber()).isEqualTo("RCV-20261211-0001");
        assertThat(result.total()).isEqualByComparingTo("150.00");
    }

    @Test
    void aTypedAmountIsKeptAndTheRestFillsTheOthers() {
        receiptService.record(request(
                List.of(new ReceiptRequestDTO.Invoice(2L, new BigDecimal("30.00")),
                        new ReceiptRequestDTO.Invoice(1L, null)),
                "100.00"));

        verify(paymentService).createReceipt(any(), anyList(), allocations.capture(), any(), any());
        assertThat(allocations.getValue().get(0).debt()).isSameAs(newer);
        assertThat(allocations.getValue().get(0).amount()).isEqualByComparingTo("30.00");
        assertThat(allocations.getValue().get(1).debt()).isSameAs(older);
        assertThat(allocations.getValue().get(1).amount()).isEqualByComparingTo("70.00");
    }

    @Test
    void theMoneyReceivedMustMatchWhatTheInvoicesTake() {
        assertThatThrownBy(() -> receiptService.record(request(
                List.of(new ReceiptRequestDTO.Invoice(1L, null)), "150.00")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Pick more invoices");

        verify(paymentService, never()).createReceipt(any(), anyList(), anyList(), any(), any());
    }

    @Test
    void typedAmountsCannotAddUpToMoreThanWasReceived() {
        assertThatThrownBy(() -> receiptService.record(request(
                List.of(new ReceiptRequestDTO.Invoice(1L, new BigDecimal("80.00")),
                        new ReceiptRequestDTO.Invoice(2L, new BigDecimal("80.00"))), "100.00")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("more than");

        verify(paymentService, never()).createReceipt(any(), anyList(), anyList(), any(), any());
    }

    @Test
    void anInvoiceOfAnotherCustomerIsRefused() {
        Customer other = new Customer();
        other.setId(9L);
        newer.setCustomer(other);

        assertThatThrownBy(() -> receiptService.record(request(
                List.of(new ReceiptRequestDTO.Invoice(2L, null)), "50.00")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("different customer");
    }

    @Test
    void theSameInvoiceTwiceIsRefused() {
        assertThatThrownBy(() -> receiptService.record(request(
                List.of(new ReceiptRequestDTO.Invoice(1L, null), new ReceiptRequestDTO.Invoice(1L, null)),
                "50.00")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("twice");
    }

    @Test
    void repeatingARequestKeyGivesBackTheFirstReceipt() {
        Payment first = new Payment();
        first.setId(50L);
        first.setReceiptNumber("RCV-20261211-0001");
        first.setAmount(new BigDecimal("100.00"));
        when(paymentRepository.findByIdempotencyKey("abc")).thenReturn(Optional.of(first));
        PaymentAllocation allocation = new PaymentAllocation();
        allocation.setDebt(older);
        allocation.setAmount(new BigDecimal("100.00"));
        when(allocationRepository.findByPaymentId(50L)).thenReturn(List.of(allocation));

        ReceiptRequestDTO again = new ReceiptRequestDTO(7L, List.of(new ReceiptRequestDTO.Invoice(1L, null)),
                List.of(new PaymentLineRequestDTO("CASH", null, new BigDecimal("100.00"), null, null, null)),
                null, "abc", null);
        ReceiptResult result = receiptService.record(again);

        assertThat(result.receiptNumber()).isEqualTo("RCV-20261211-0001");
        assertThat(result.invoices()).hasSize(1);
        verify(paymentService, never()).createReceipt(any(), anyList(), anyList(), any(), any());
    }

    @Test
    void extraMoneyIsKeptAsAnAdvanceWhenAsked() {
        ReceiptResult result = receiptService.record(requestWith(
                List.of(new ReceiptRequestDTO.Invoice(1L, null)), "150.00", "ADVANCE"));

        ArgumentCaptor<CustomerCredit> saved = ArgumentCaptor.forClass(CustomerCredit.class);
        verify(creditRepository).save(saved.capture());
        assertThat(saved.getValue().getAmount()).isEqualByComparingTo("50.00");
        assertThat(saved.getValue().getCustomer()).isSameAs(customer);
        assertThat(saved.getValue().getPayment().getReceiptNumber()).isEqualTo("RCV-20261211-0001");
        assertThat(result.advance()).isEqualByComparingTo("50.00");
        verify(debtService).applyPayment(eq(older), argThat(a -> a.compareTo(new BigDecimal("100.00")) == 0),
                eq("RCV-20261211-0001"));
    }

    @Test
    void noAdvanceIsCreatedWhenTheInvoicesTakeEverything() {
        ReceiptResult result = receiptService.record(requestWith(
                List.of(new ReceiptRequestDTO.Invoice(1L, null)), "100.00", "ADVANCE"));

        verify(creditRepository, never()).save(any());
        assertThat(result.advance()).isEqualByComparingTo("0");
    }

    @Test
    void choosingAdvanceDoesNotAllowTypedAmountsAboveWhatWasReceived() {
        assertThatThrownBy(() -> receiptService.record(requestWith(
                List.of(new ReceiptRequestDTO.Invoice(1L, new BigDecimal("80.00")),
                        new ReceiptRequestDTO.Invoice(2L, new BigDecimal("80.00"))), "100.00", "ADVANCE")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("more than");
    }

    @Test
    void aRepeatedRequestStillReportsTheAdvanceThatReceiptCreated() {
        Payment first = new Payment();
        first.setId(50L);
        first.setReceiptNumber("RCV-20261211-0001");
        first.setAmount(new BigDecimal("150.00"));
        when(paymentRepository.findByIdempotencyKey("abc")).thenReturn(Optional.of(first));
        when(allocationRepository.findByPaymentId(50L)).thenReturn(List.of());
        CustomerCredit credit = new CustomerCredit();
        credit.setAmount(new BigDecimal("50.00"));
        when(creditRepository.findByPaymentId(50L)).thenReturn(List.of(credit));

        ReceiptResult result = receiptService.record(new ReceiptRequestDTO(7L,
                List.of(new ReceiptRequestDTO.Invoice(1L, null)),
                List.of(new PaymentLineRequestDTO("CASH", null, new BigDecimal("150.00"), null, null, null)),
                null, "abc", null, "ADVANCE"));

        assertThat(result.advance()).isEqualByComparingTo("50.00");
    }

    private Debt debt(Long id, LocalDateTime saleDate) {
        Sale sale = new Sale();
        sale.setSaleCode("SALE-" + id);
        sale.setDate(saleDate);
        Debt debt = new Debt();
        debt.setId(id);
        debt.setSale(sale);
        debt.setCustomer(customer);
        debt.setAmountOwed(new BigDecimal("100.00"));
        debt.setAmountPaid(new BigDecimal("0.00"));
        debt.setPaymentStatus(PaymentStatus.PENDING);
        return debt;
    }

    private ReceiptRequestDTO request(List<ReceiptRequestDTO.Invoice> invoices, String cash) {
        return new ReceiptRequestDTO(7L, invoices,
                List.of(new PaymentLineRequestDTO("CASH", null, new BigDecimal(cash), null, null, null)),
                null, null, null);
    }

    private ReceiptRequestDTO requestWith(List<ReceiptRequestDTO.Invoice> invoices, String cash, String overpayment) {
        return new ReceiptRequestDTO(7L, invoices,
                List.of(new PaymentLineRequestDTO("CASH", null, new BigDecimal(cash), null, null, null)),
                null, null, null, overpayment);
    }
}