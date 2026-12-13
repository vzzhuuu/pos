package com.vince.pos.sales;

import com.vince.pos.identity.User;
import com.vince.pos.partners.Customer;
import com.vince.pos.payments.debts.Debt;
import com.vince.pos.payments.PaymentStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The debts list used to crash (500) as soon as one debt existed, because the sale's user came back
// as a placeholder the JSON writer can't handle. The older tests only looked at an empty list.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
@Transactional
class DebtListApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private EntityManager em;

    @Test
    @WithMockUser(roles = "CASHIER")
    void aDebtComesBackWithItsCustomerAndTheSaleAndWhoMadeIt() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);

        User cashier = new User();
        cashier.setUsername("cashier-" + tag);
        cashier.setPassword("not-a-real-password-hash");
        cashier.setRole("CASHIER");
        em.persist(cashier);

        Customer customer = new Customer();
        customer.setName("Debtor " + tag);
        em.persist(customer);

        Sale sale = new Sale();
        sale.setUser(cashier);
        sale.setCustomer(customer);
        sale.setDate(LocalDateTime.now());
        sale.setPaymentStatus(PaymentStatus.PENDING);
        em.persist(sale);

        Debt debt = new Debt();
        debt.setSale(sale);
        debt.setCustomer(customer);
        debt.setAmountOwed(new BigDecimal("100.00"));
        debt.setDueDate(LocalDateTime.now().plusDays(7));
        debt.setPaymentStatus(PaymentStatus.PENDING);
        em.persist(debt);

        // Forget everything this test just created, so the list has to load it from the database
        // again, the way a real request does.
        em.flush();
        em.clear();

        mockMvc.perform(get("/api/debts/search").param("q", tag))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].customer.name").value("Debtor " + tag))
                .andExpect(jsonPath("$.content[0].sale.user.username").value("cashier-" + tag));
    }
}