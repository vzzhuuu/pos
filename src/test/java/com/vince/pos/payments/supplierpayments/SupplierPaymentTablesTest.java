package com.vince.pos.payments.supplierpayments;

import com.vince.pos.partners.Supplier;
import com.vince.pos.partners.SupplierBankAccount;
import com.vince.pos.partners.SupplierBankAccountRepository;
import com.vince.pos.partners.SupplierRepository;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.payments.accounts.PaymentMethodRepository;
import com.vince.pos.payments.payables.Payable;
import com.vince.pos.payments.payables.PayableRepository;
import com.vince.pos.purchasing.Purchase;
import com.vince.pos.purchasing.PurchaseRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles({"local", "test"})
class SupplierPaymentTablesTest {

    @Autowired SupplierPaymentRepository payments;
    @Autowired SupplierPaymentLineRepository lines;
    @Autowired SupplierPaymentAllocationRepository allocations;
    @Autowired SupplierRepository suppliers;
    @Autowired SupplierBankAccountRepository bankAccounts;
    @Autowired PurchaseRepository purchases;
    @Autowired PayableRepository payables;
    @Autowired PaymentMethodRepository methods;
    @Autowired EntityManager em;

    private Supplier supplier(String name) {
        return suppliers.save(new Supplier(null, name, "1", "x"));
    }

    private Payable payable(Supplier supplier, String owed) {
        Purchase purchase = purchases.save(
                new Purchase(null, supplier, null, new BigDecimal(owed), LocalDateTime.now()));
        Payable p = new Payable();
        p.setPurchase(purchase);
        p.setSupplier(supplier);
        p.setAmountOwed(new BigDecimal(owed));
        p.setAmountPaid(BigDecimal.ZERO);
        p.setPaymentStatus(PaymentStatus.PENDING);
        return payables.save(p);
    }

    private SupplierPayment payment(Supplier supplier, String number, String amount) {
        SupplierPayment p = new SupplierPayment();
        p.setPaymentNumber(number);
        p.setSupplier(supplier);
        p.setAmount(new BigDecimal(amount));
        p.setPaidAt(LocalDateTime.now());
        p.setCreatedBy("tester");
        return p;
    }

    private SupplierPaymentLine line(SupplierPayment payment, String methodCode, String amount) {
        SupplierPaymentLine l = new SupplierPaymentLine();
        l.setPayment(payment);
        l.setMethod(methods.findByCode(methodCode).orElseThrow());
        l.setAmount(new BigDecimal(amount));
        return l;
    }

    @Test
    void onePaymentCanBeSplitAcrossTwoPayables() {
        Supplier s = supplier("Pay Tables Supplier A");
        SupplierPayment payment = payments.save(payment(s, "PAY-20261223-0001", "500.00"));
        Payable first = payable(s, "300.00");
        Payable second = payable(s, "400.00");

        allocations.save(new SupplierPaymentAllocation(null, payment, first, new BigDecimal("300.00")));
        allocations.save(new SupplierPaymentAllocation(null, payment, second, new BigDecimal("200.00")));

        List<SupplierPaymentAllocation> found = allocations.findByPaymentId(payment.getId());
        assertThat(found).hasSize(2);
        assertThat(found.stream().map(SupplierPaymentAllocation::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("500.00");
        assertThat(allocations.findByPayableIdOrderByIdAsc(first.getId())).hasSize(1);
    }

    @Test
    void aPaymentCanUseSeveralMethodsAndKeepsTheSupplierAccountAsItWasPaid() {
        Supplier s = supplier("Pay Tables Supplier B");
        SupplierBankAccount account = new SupplierBankAccount();
        account.setSupplier(s);
        account.setBankName("BCA");
        account.setAccountNumber("123");
        account.setAccountHolder("PT Fresh");
        account.setPrimary(true);
        account = bankAccounts.save(account);

        SupplierPayment payment = payments.save(payment(s, "PAY-20261223-0002", "300.00"));
        lines.save(line(payment, "CASH", "100.00"));
        SupplierPaymentLine bank = line(payment, "BANK_TRANSFER", "150.00");
        bank.setSupplierAccount(account);
        bank.setToBankName(account.getBankName());
        bank.setToAccountNumber(account.getAccountNumber());
        bank.setToAccountHolder(account.getAccountHolder());
        lines.save(bank);
        SupplierPaymentLine cheque = line(payment, "CHEQUE", "50.00");
        cheque.setChequeNumber("CK-001");
        cheque.setChequeDueDate(LocalDate.of(2027, 1, 15));
        lines.save(cheque);

        // The supplier later changes bank details; the payment must still say what was true then
        account.setAccountNumber("999");
        bankAccounts.save(account);
        em.flush();
        em.clear();

        List<SupplierPaymentLine> found = lines.findByPaymentId(payment.getId());
        assertThat(found).hasSize(3);
        SupplierPaymentLine reloadedBank = found.stream()
                .filter(l -> l.getToAccountNumber() != null).findFirst().orElseThrow();
        assertThat(reloadedBank.getToAccountNumber()).isEqualTo("123");
        assertThat(reloadedBank.getSupplierAccount().getAccountNumber()).isEqualTo("999");
        assertThat(found.stream().anyMatch(l -> "CK-001".equals(l.getChequeNumber())
                && LocalDate.of(2027, 1, 15).equals(l.getChequeDueDate()))).isTrue();
    }

    @Test
    void aPaymentNumberIsNeverUsedTwice() {
        Supplier s = supplier("Pay Tables Supplier C");
        payments.saveAndFlush(payment(s, "PAY-20261223-0003", "10.00"));

        assertThatThrownBy(() -> payments.saveAndFlush(payment(s, "PAY-20261223-0003", "20.00")))
                .hasRootCauseInstanceOf(java.sql.SQLException.class);
    }

    @Test
    void aPaymentOfZeroIsRefusedByTheDatabase() {
        Supplier s = supplier("Pay Tables Supplier D");

        assertThatThrownBy(() -> payments.saveAndFlush(payment(s, "PAY-20261223-0004", "0.00")))
                .hasRootCauseInstanceOf(java.sql.SQLException.class);
    }
}