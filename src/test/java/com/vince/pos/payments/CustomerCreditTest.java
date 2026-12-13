package com.vince.pos.payments;

import com.vince.pos.partners.Customer;
import com.vince.pos.payments.receipts.CustomerCredit;
import com.vince.pos.payments.receipts.CustomerCreditRepository;
import com.vince.pos.payments.receipts.Payment;
import com.vince.pos.payments.receipts.PaymentRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles({"local", "test"})
class CustomerCreditTest {

    @Autowired private CustomerCreditRepository credits;
    @Autowired private PaymentRepository payments;
    @Autowired private EntityManager em;

    @Test
    void theBalanceIsWhatIsLeftAcrossAllTheCustomersCredits() {
        Customer anna = customer("Anna");
        Customer budi = customer("Budi");
        credit(anna, "RCV-TEST-0001", "200.00", "50.00");
        credit(anna, "RCV-TEST-0002", "100.00", "0.00");
        credit(budi, "RCV-TEST-0003", "999.00", "0.00");
        em.flush();
        em.clear();

        assertThat(credits.balanceFor(anna.getId())).isEqualByComparingTo("250.00");   // 150 + 100
        assertThat(credits.balanceFor(customer("Citra").getId())).isEqualByComparingTo("0");
    }

    @Test
    void availableCreditsComeOldestFirstAndSkipUsedUpOnes() {
        Customer anna = customer("Anna");
        credit(anna, "RCV-TEST-0004", "100.00", "100.00");   // all used
        credit(anna, "RCV-TEST-0005", "80.00", "30.00");
        credit(anna, "RCV-TEST-0006", "60.00", "0.00");
        em.flush();
        em.clear();

        assertThat(credits.findAvailable(anna.getId()))
                .extracting(c -> c.getPayment().getReceiptNumber())
                .containsExactly("RCV-TEST-0005", "RCV-TEST-0006");
    }

    @Test
    void aCreditCannotBeUsedBeyondItsAmount() {
        Customer anna = customer("Anna");
        assertThatThrownBy(() -> {
            credit(anna, "RCV-TEST-0007", "50.00", "60.00");
            em.flush();
        }).hasRootCauseInstanceOf(java.sql.SQLException.class);   // the database refuses it
    }

    private Customer customer(String name) {
        Customer customer = new Customer();
        customer.setName(name);
        em.persist(customer);
        return customer;
    }

    private void credit(Customer customer, String receiptNumber, String amount, String used) {
        Payment payment = new Payment();
        payment.setReceiptNumber(receiptNumber);
        payment.setCustomer(customer);
        payment.setAmount(new BigDecimal(amount));
        payment.setPaidAt(LocalDateTime.of(2026, 12, 12, 10, 0));
        payment.setCreatedBy("tester");
        payments.save(payment);

        CustomerCredit credit = new CustomerCredit();
        credit.setCustomer(customer);
        credit.setPayment(payment);
        credit.setAmount(new BigDecimal(amount));
        credit.setUsed(new BigDecimal(used));
        credits.save(credit);
    }
}