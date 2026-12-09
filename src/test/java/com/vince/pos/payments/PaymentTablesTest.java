package com.vince.pos.payments;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles({"local", "test"})
class PaymentTablesTest {

    @Autowired private PaymentMethodRepository methods;
    @Autowired private PaymentRepository payments;
    @Autowired private PaymentAllocationRepository allocations;
    @Autowired private DebtRepository debts;
    @Autowired private EntityManager em;

    @Test
    void startingMethodsAreThere() {
        assertThat(methods.findByCode("CASH")).isPresent();
        assertThat(methods.findByCode("BANK_TRANSFER").orElseThrow().isNeedsAccount()).isTrue();
        assertThat(methods.findByCode("CHEQUE").orElseThrow().isNeedsChequeInfo()).isTrue();
        assertThat(methods.count()).isEqualTo(5);
    }

    @Test
    void onePaymentCanBeSplitAcrossTwoDebts() {
        Payment payment = newPayment("RCV-20261209-0001", "500.00");
        payments.save(payment);

        Debt first = debts.save(new Debt());
        Debt second = debts.save(new Debt());
        allocate(payment, first, "300.00");
        allocate(payment, second, "200.00");
        em.flush();
        em.clear();

        List<PaymentAllocation> forPayment = allocations.findByPaymentId(payment.getId());
        assertThat(forPayment).hasSize(2);
        assertThat(forPayment.stream().map(PaymentAllocation::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("500.00");
        assertThat(allocations.findByDebtId(first.getId())).hasSize(1);
    }

    @Test
    void aReceiptNumberCanOnlyBeUsedOnce() {
        payments.saveAndFlush(newPayment("RCV-20261209-0002", "100.00"));

        assertThatThrownBy(() -> payments.saveAndFlush(newPayment("RCV-20261209-0002", "50.00")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Payment newPayment(String receiptNumber, String amount) {
        Payment payment = new Payment();
        payment.setReceiptNumber(receiptNumber);
        payment.setMethod(methods.findByCode("CASH").orElseThrow());
        payment.setAmount(new BigDecimal(amount));
        payment.setPaidAt(LocalDateTime.of(2026, 12, 9, 10, 0));
        payment.setCreatedBy("tester");
        return payment;
    }

    private void allocate(Payment payment, Debt debt, String amount) {
        PaymentAllocation allocation = new PaymentAllocation();
        allocation.setPayment(payment);
        allocation.setDebt(debt);
        allocation.setAmount(new BigDecimal(amount));
        allocations.save(allocation);
    }
}