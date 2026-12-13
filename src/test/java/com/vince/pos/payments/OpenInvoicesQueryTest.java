package com.vince.pos.payments;

import com.vince.pos.partners.Customer;
import com.vince.pos.payments.debts.Debt;
import com.vince.pos.payments.debts.DebtRepository;
import com.vince.pos.payments.receipts.OpenCustomerDTO;
import com.vince.pos.sales.Sale;
import com.vince.pos.shared.DocumentStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles({"local", "test"})
class OpenInvoicesQueryTest {

    @Autowired private DebtRepository debts;
    @Autowired private EntityManager em;

    @Test
    void onlyUnpaidInvoicesOnSalesThatStillCountAreListedOldestFirst() {
        Customer anna = customer("Anna");
        Customer budi = customer("Budi");
        debt(anna, "TEST-S2", LocalDateTime.of(2026, 11, 20, 9, 0), "50.00", "20.00", PaymentStatus.PARTIAL, DocumentStatus.POSTED);
        debt(anna, "TEST-S1", LocalDateTime.of(2026, 11, 1, 9, 0), "100.00", "0.00", PaymentStatus.PENDING, DocumentStatus.POSTED);
        debt(anna, "TEST-S3", LocalDateTime.of(2026, 11, 5, 9, 0), "30.00", "30.00", PaymentStatus.SETTLED, DocumentStatus.POSTED);
        debt(anna, "TEST-S4", LocalDateTime.of(2026, 11, 6, 9, 0), "40.00", "0.00", PaymentStatus.PENDING, DocumentStatus.REVERSED);
        debt(budi, "TEST-S5", LocalDateTime.of(2026, 11, 7, 9, 0), "10.00", "10.00", PaymentStatus.SETTLED, DocumentStatus.POSTED);
        em.flush();
        em.clear();

        List<Debt> open = debts.findOpenForCustomer(anna.getId(), PaymentStatus.SETTLED, DocumentStatus.POSTED);
        assertThat(open).extracting(d -> d.getSale().getSaleCode()).containsExactly("TEST-S1", "TEST-S2");

        List<OpenCustomerDTO> totals = debts.openTotalsByCustomer(PaymentStatus.SETTLED, DocumentStatus.POSTED);
        OpenCustomerDTO annaTotal = totals.stream()
                .filter(t -> t.customerId().equals(anna.getId())).findFirst().orElseThrow();
        assertThat(annaTotal.remaining()).isEqualByComparingTo("130.00");   // 100.00 + (50.00 - 20.00)
        assertThat(annaTotal.invoices()).isEqualTo(2L);
        assertThat(totals).extracting(OpenCustomerDTO::customerId).doesNotContain(budi.getId());
    }

    private Customer customer(String name) {
        Customer customer = new Customer();
        customer.setName(name);
        em.persist(customer);
        return customer;
    }

    private void debt(Customer customer, String saleCode, LocalDateTime date, String owed, String paid,
                      PaymentStatus status, DocumentStatus saleStatus) {
        Sale sale = new Sale();
        sale.setCustomer(customer);
        sale.setSaleCode(saleCode);
        sale.setDate(date);
        sale.setStatus(saleStatus);
        em.persist(sale);

        Debt debt = new Debt();
        debt.setSale(sale);
        debt.setCustomer(customer);
        debt.setAmountOwed(new BigDecimal(owed));
        debt.setAmountPaid(new BigDecimal(paid));
        debt.setPaymentStatus(status);
        em.persist(debt);
    }
}