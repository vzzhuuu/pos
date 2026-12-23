package com.vince.pos.payments.supplierpayments;

import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.identity.User;
import com.vince.pos.partners.Supplier;
import com.vince.pos.partners.SupplierBankAccount;
import com.vince.pos.partners.SupplierBankAccountRepository;
import com.vince.pos.payments.SupplierPaymentMade;
import com.vince.pos.payments.accounts.PaymentAccount;
import com.vince.pos.payments.accounts.PaymentAccountRepository;
import com.vince.pos.payments.accounts.PaymentMethod;
import com.vince.pos.payments.accounts.PaymentMethodRepository;
import com.vince.pos.payments.payables.Payable;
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
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplierPaymentServiceTest {

    @Mock SupplierPaymentRepository paymentRepository;
    @Mock SupplierPaymentLineRepository lineRepository;
    @Mock SupplierPaymentAllocationRepository allocationRepository;
    @Mock PaymentMethodRepository methodRepository;
    @Mock PaymentAccountRepository accountRepository;
    @Mock SupplierBankAccountRepository supplierAccounts;
    @Mock DocumentNumberService documentNumberService;
    @Mock CurrentUserService currentUserService;
    @Mock ApplicationEventPublisher events;
    @InjectMocks SupplierPaymentService service;

    private Supplier supplier;

    private PaymentMethod method(String code, String type, boolean reference, boolean account, boolean cheque) {
        PaymentMethod m = new PaymentMethod();
        m.setCode(code);
        m.setName(code);
        m.setMethodType(type);
        m.setNeedsReference(reference);
        m.setNeedsAccount(account);
        m.setNeedsChequeInfo(cheque);
        m.setActive(true);
        return m;
    }

    private SupplierPaymentLineRequestDTO request(String code, Long shopAccountId, Long supplierAccountId,
                                                  String amount, String reference, String chequeNumber,
                                                  LocalDate chequeDue) {
        return new SupplierPaymentLineRequestDTO(code, shopAccountId, supplierAccountId,
                new BigDecimal(amount), reference, chequeNumber, chequeDue);
    }

    private SupplierBankAccount supplierAccount(long id, long ownerId, String number) {
        SupplierBankAccount a = new SupplierBankAccount();
        a.setId(id);
        a.setSupplier(new Supplier(ownerId, "Owner " + ownerId, "1", "x"));
        a.setBankName("BCA");
        a.setAccountNumber(number);
        a.setAccountHolder("PT Fresh");
        a.setActive(true);
        return a;
    }

    @BeforeEach
    void setUp() {
        supplier = new Supplier(3L, "Fresh Wholesale", "03 5550 1111", "4 Dock Rd");
        User user = new User();
        user.setUsername("owner1");
        lenient().when(currentUserService.require()).thenReturn(user);
        lenient().when(documentNumberService.nextSupplierPaymentCode(any())).thenReturn("PAY-20261223-0001");
        lenient().when(paymentRepository.save(any(SupplierPayment.class))).thenAnswer(call -> {
            SupplierPayment saved = call.getArgument(0);
            saved.setId(99L);
            return saved;
        });
        lenient().when(methodRepository.findByCode("CASH"))
                .thenReturn(Optional.of(method("CASH", "CASH", false, false, false)));
        lenient().when(methodRepository.findByCode("BANK_TRANSFER"))
                .thenReturn(Optional.of(method("BANK_TRANSFER", "BANK", true, true, false)));
        lenient().when(methodRepository.findByCode("CHEQUE"))
                .thenReturn(Optional.of(method("CHEQUE", "CHEQUE_GIRO", true, false, true)));
    }

    @Test
    void aPaymentIsSavedWithItsLinesAllocationsAndAnnouncement() {
        Payable payable = new Payable();
        payable.setId(5L);
        SupplierPaymentLine line = service.buildLine(request(null, null, null, "20.00", null, null, null), supplier);

        SupplierPayment saved = service.createPayment(supplier, List.of(line),
                List.of(new PayableShare(payable, new BigDecimal("20.00"))), "  monthly settle ", null);

        assertThat(saved.getPaymentNumber()).isEqualTo("PAY-20261223-0001");
        assertThat(saved.getCreatedBy()).isEqualTo("owner1");
        assertThat(saved.getAmount()).isEqualByComparingTo("20.00");
        assertThat(saved.getNote()).isEqualTo("monthly settle");
        assertThat(line.getMethod().getCode()).isEqualTo("CASH");     // no method means cash
        verify(lineRepository).save(line);

        ArgumentCaptor<SupplierPaymentAllocation> allocation = ArgumentCaptor.forClass(SupplierPaymentAllocation.class);
        verify(allocationRepository).save(allocation.capture());
        assertThat(allocation.getValue().getPayable()).isSameAs(payable);
        assertThat(allocation.getValue().getAmount()).isEqualByComparingTo("20.00");

        ArgumentCaptor<SupplierPaymentMade> event = ArgumentCaptor.forClass(SupplierPaymentMade.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().paymentNumber()).isEqualTo("PAY-20261223-0001");
        assertThat(event.getValue().supplierId()).isEqualTo(3L);
        assertThat(event.getValue().lines()).hasSize(1);
    }

    @Test
    void aBankTransferNeedsTheShopAccountItIsPaidFrom() {
        assertThatThrownBy(() -> service.buildLine(
                request("BANK_TRANSFER", null, null, "5.00", "TRX-1", null, null), supplier))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("shop account");
    }

    @Test
    void aBankTransferUsesTheSuppliersMainAccountAndCopiesItsDetails() {
        PaymentAccount shop = new PaymentAccount();
        shop.setId(8L);
        shop.setActive(true);
        when(accountRepository.findById(8L)).thenReturn(Optional.of(shop));
        SupplierBankAccount main = supplierAccount(21L, 3L, "123");
        when(supplierAccounts.findBySupplierIdAndActiveTrueOrderByPrimaryDescIdAsc(3L)).thenReturn(List.of(main));

        SupplierPaymentLine line = service.buildLine(
                request("BANK_TRANSFER", 8L, null, "5.00", "TRX-1", null, null), supplier);

        assertThat(line.getAccount()).isSameAs(shop);
        assertThat(line.getSupplierAccount()).isSameAs(main);
        assertThat(line.getToBankName()).isEqualTo("BCA");
        assertThat(line.getToAccountNumber()).isEqualTo("123");
        assertThat(line.getToAccountHolder()).isEqualTo("PT Fresh");
    }

    @Test
    void aSupplierWithNoBankAccountCannotBePaidByTransfer() {
        PaymentAccount shop = new PaymentAccount();
        shop.setId(8L);
        shop.setActive(true);
        when(accountRepository.findById(8L)).thenReturn(Optional.of(shop));
        when(supplierAccounts.findBySupplierIdAndActiveTrueOrderByPrimaryDescIdAsc(3L)).thenReturn(List.of());

        assertThatThrownBy(() -> service.buildLine(
                request("BANK_TRANSFER", 8L, null, "5.00", "TRX-1", null, null), supplier))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("no bank account");
    }

    @Test
    void aBankAccountOfAnotherSupplierIsRefused() {
        PaymentAccount shop = new PaymentAccount();
        shop.setId(8L);
        shop.setActive(true);
        when(accountRepository.findById(8L)).thenReturn(Optional.of(shop));
        when(supplierAccounts.findById(9L)).thenReturn(Optional.of(supplierAccount(9L, 99L, "555")));

        assertThatThrownBy(() -> service.buildLine(
                request("BANK_TRANSFER", 8L, 9L, "5.00", "TRX-1", null, null), supplier))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("different supplier");
    }

    @Test
    void aChequeNeedsItsNumberAndDueDate() {
        assertThatThrownBy(() -> service.buildLine(
                request("CHEQUE", null, null, "5.00", "ref", "CK-001", null), supplier))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("due date");

        SupplierPaymentLine line = service.buildLine(
                request("CHEQUE", null, null, "5.00", "ref", "CK-001", LocalDate.of(2027, 1, 15)), supplier);
        assertThat(line.getChequeNumber()).isEqualTo("CK-001");
        assertThat(line.getSupplierAccount()).isNull();   // a cheque has no bank transfer target
    }

    @Test
    void anAmountOfZeroOrAnUnknownMethodIsRefused() {
        assertThatThrownBy(() -> service.buildLine(request("CASH", null, null, "0.00", null, null, null), supplier))
                .isInstanceOf(ValidationException.class).hasMessageContaining("above 0");
        assertThatThrownBy(() -> service.buildLine(request("BITCOIN", null, null, "5.00", null, null, null), supplier))
                .isInstanceOf(ValidationException.class).hasMessageContaining("Unknown payment method");
    }

    @Test
    void aReceiveOnlyMethodCannotPayASupplier() {
        PaymentMethod qris = method("QRIS", "OTHER", true, true, false);
        qris.setDirection(com.vince.pos.payments.accounts.PaymentDirection.IN);
        when(methodRepository.findByCode("QRIS")).thenReturn(Optional.of(qris));

        assertThatThrownBy(() -> service.buildLine(
                request("QRIS", null, null, "5.00", "ref", null, null), supplier))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("can only be used to receive money");
    }
}