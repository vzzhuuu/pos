package com.vince.pos.payments.receipts;

import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.identity.User;
import com.vince.pos.partners.Customer;
import com.vince.pos.payments.PaymentReceived;
import com.vince.pos.payments.accounts.PaymentAccount;
import com.vince.pos.payments.accounts.PaymentAccountRepository;
import com.vince.pos.payments.accounts.PaymentMethod;
import com.vince.pos.payments.accounts.PaymentMethodRepository;
import com.vince.pos.payments.debts.Debt;
import com.vince.pos.payments.debts.DebtPaymentRequestDTO;
import com.vince.pos.shared.DocumentNumberService;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private PaymentAllocationRepository allocationRepository;
    @Mock private PaymentMethodRepository methodRepository;
    @Mock private PaymentAccountRepository accountRepository;
    @Mock private DocumentNumberService documentNumberService;
    @Mock private CurrentUserService currentUserService;
    @Mock private ApplicationEventPublisher events;
    @Mock private PaymentLineRepository lineRepository;

    @InjectMocks private PaymentService paymentService;

    private Debt debt;

    @BeforeEach
    void setUp() {
        Customer customer = new Customer();
        customer.setId(7L);
        debt = new Debt();
        debt.setId(5L);
        debt.setCustomer(customer);

        User user = new User();
        user.setUsername("cashier1");
        lenient().when(currentUserService.require()).thenReturn(user);
        lenient().when(documentNumberService.nextReceiptCode(any())).thenReturn("RCV-20261209-0001");
        lenient().when(paymentRepository.save(any(Payment.class))).thenAnswer(call -> {
            Payment saved = call.getArgument(0);
            saved.setId(99L);
            return saved;
        });
        lenient().when(methodRepository.findByCode("CASH")).thenReturn(Optional.of(method("CASH", false, false, false)));
        lenient().when(methodRepository.findByCode("BANK_TRANSFER")).thenReturn(Optional.of(method("BANK_TRANSFER", true, true, false)));
        lenient().when(methodRepository.findByCode("CHEQUE")).thenReturn(Optional.of(method("CHEQUE", true, false, true)));
    }

    @Test
    void noMethodMeansCashAndSavesReceiptAllocationAndAnnouncement() {
        Payment saved = paymentService.recordForDebt(debt, new BigDecimal("20.00"), new DebtPaymentRequestDTO());

        assertThat(saved.getReceiptNumber()).isEqualTo("RCV-20261209-0001");
        assertThat(saved.getCreatedBy()).isEqualTo("cashier1");

        ArgumentCaptor<PaymentLine> line = ArgumentCaptor.forClass(PaymentLine.class);
        verify(lineRepository).save(line.capture());
        assertThat(line.getValue().getMethod().getCode()).isEqualTo("CASH");
        assertThat(line.getValue().getAmount()).isEqualByComparingTo("20.00");

        ArgumentCaptor<PaymentAllocation> allocation = ArgumentCaptor.forClass(PaymentAllocation.class);
        verify(allocationRepository).save(allocation.capture());
        assertThat(allocation.getValue().getDebt()).isSameAs(debt);
        assertThat(allocation.getValue().getAmount()).isEqualByComparingTo("20.00");

        ArgumentCaptor<PaymentReceived> event = ArgumentCaptor.forClass(PaymentReceived.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().receiptNumber()).isEqualTo("RCV-20261209-0001");
        assertThat(event.getValue().customerId()).isEqualTo(7L);
        assertThat(event.getValue().lines()).hasSize(1);
        assertThat(event.getValue().lines().get(0).methodCode()).isEqualTo("CASH");
    }

    @Test
    void aBankTransferNeedsTheShopAccountAndAReference() {
        DebtPaymentRequestDTO noAccount = new DebtPaymentRequestDTO();
        noAccount.setMethodCode("BANK_TRANSFER");
        noAccount.setReference("TRX-1");
        assertThatThrownBy(() -> paymentService.recordForDebt(debt, new BigDecimal("5.00"), noAccount))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("shop account");

        PaymentAccount account = new PaymentAccount();
        account.setId(3L);
        lenient().when(accountRepository.findById(3L)).thenReturn(Optional.of(account));
        DebtPaymentRequestDTO noReference = new DebtPaymentRequestDTO();
        noReference.setMethodCode("BANK_TRANSFER");
        noReference.setAccountId(3L);
        assertThatThrownBy(() -> paymentService.recordForDebt(debt, new BigDecimal("5.00"), noReference))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("reference");

        verify(paymentRepository, never()).save(any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void aChequeNeedsItsNumberAndDueDate() {
        DebtPaymentRequestDTO request = new DebtPaymentRequestDTO();
        request.setMethodCode("CHEQUE");
        request.setReference("BCA");
        assertThatThrownBy(() -> paymentService.recordForDebt(debt, new BigDecimal("5.00"), request))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("due date");

        request.setChequeNumber("CH-001");
        request.setChequeDueDate(LocalDate.of(2027, 1, 15));
        paymentService.recordForDebt(debt, new BigDecimal("5.00"), request);

        ArgumentCaptor<PaymentLine> line = ArgumentCaptor.forClass(PaymentLine.class);
        verify(lineRepository).save(line.capture());
        assertThat(line.getValue().getChequeNumber()).isEqualTo("CH-001");
    }

    @Test
    void anUnknownMethodIsRefused() {
        DebtPaymentRequestDTO request = new DebtPaymentRequestDTO();
        request.setMethodCode("BITCOIN");

        assertThatThrownBy(() -> paymentService.recordForDebt(debt, new BigDecimal("5.00"), request))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Unknown payment method");
    }

    @Test
    void movingReceiptsMovesWholeOnesFirstAndSplitsTheLast() {
        Debt to = new Debt();
        to.setId(6L);
        Payment first = new Payment();
        Payment second = new Payment();
        PaymentAllocation a1 = allocationOf(first, "300.00");
        PaymentAllocation a2 = allocationOf(second, "200.00");
        lenient().when(allocationRepository.findByDebtIdOrderByIdAsc(5L)).thenReturn(List.of(a1, a2));

        BigDecimal moved = paymentService.moveAllocations(debt, to, new BigDecimal("400.00"));

        assertThat(moved).isEqualByComparingTo("400.00");
        assertThat(a1.getDebt()).isSameAs(to);                           // moved whole
        assertThat(a2.getDebt()).isNull();                               // stays where it was...
        assertThat(a2.getAmount()).isEqualByComparingTo("100.00");       // ...with what is left
        verify(allocationRepository).save(argThat(a -> a.getDebt() == to
                && a.getPayment() == second && a.getAmount().compareTo(new BigDecimal("100.00")) == 0));
    }

    @Test
    void movingMoreThanTheOldDebtHasReceiptsForOnlyMovesWhatExists() {
        Debt to = new Debt();
        to.setId(6L);
        PaymentAllocation only = allocationOf(new Payment(), "50.00");
        lenient().when(allocationRepository.findByDebtIdOrderByIdAsc(5L)).thenReturn(List.of(only));

        BigDecimal moved = paymentService.moveAllocations(debt, to, new BigDecimal("80.00"));

        assertThat(moved).isEqualByComparingTo("50.00");
    }

    @Test
    void aPayOutOnlyMethodCannotTakeACustomersMoney() {
        PaymentMethod payout = new PaymentMethod();
        payout.setCode("PAYOUT");
        payout.setName("Payout");
        payout.setActive(true);
        payout.setDirection(com.vince.pos.payments.accounts.PaymentDirection.OUT);
        when(methodRepository.findByCode("PAYOUT")).thenReturn(Optional.of(payout));
        DebtPaymentRequestDTO request = new DebtPaymentRequestDTO();
        request.setMethodCode("PAYOUT");

        assertThatThrownBy(() -> paymentService.recordForDebt(debt, new BigDecimal("5.00"), request))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("can only be used to pay out");
    }

    private PaymentAllocation allocationOf(Payment payment, String amount) {
        PaymentAllocation allocation = new PaymentAllocation();
        allocation.setPayment(payment);
        allocation.setAmount(new BigDecimal(amount));
        return allocation;
    }

    private PaymentMethod method(String code, boolean reference, boolean account, boolean cheque) {
        PaymentMethod method = new PaymentMethod();
        method.setCode(code);
        method.setName(code);
        method.setNeedsReference(reference);
        method.setNeedsAccount(account);
        method.setNeedsChequeInfo(cheque);
        return method;
    }
}