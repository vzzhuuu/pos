package com.vince.pos.partners;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles({"local", "test"})
class SupplierBankAccountTableTest {

    @Autowired SupplierRepository suppliers;
    @Autowired SupplierBankAccountRepository accounts;

    private SupplierBankAccount account(Supplier s, String number, boolean primary, boolean active) {
        SupplierBankAccount a = new SupplierBankAccount();
        a.setSupplier(s);
        a.setBankName("BCA");
        a.setAccountNumber(number);
        a.setPrimary(primary);
        a.setActive(active);
        return a;
    }

    @Test
    void aSupplierCannotHaveTwoPrimaryAccounts() {
        Supplier s = suppliers.save(new Supplier(null, "Bank Table Supplier A", "1", "x"));
        accounts.saveAndFlush(account(s, "111", true, true));

        assertThatThrownBy(() -> accounts.saveAndFlush(account(s, "222", true, true)))
                .hasRootCauseInstanceOf(java.sql.SQLException.class);
    }

    @Test
    void aSwitchedOffPrimaryAndOtherSuppliersDoNotClash() {
        Supplier a = suppliers.save(new Supplier(null, "Bank Table Supplier B", "1", "x"));
        Supplier b = suppliers.save(new Supplier(null, "Bank Table Supplier C", "1", "x"));
        accounts.saveAndFlush(account(a, "111", true, false));   // switched off, so not counted
        accounts.saveAndFlush(account(a, "222", true, true));
        accounts.saveAndFlush(account(b, "333", true, true));    // different supplier

        assertThat(accounts.findBySupplierIdOrderByPrimaryDescIdAsc(a.getId())).hasSize(2);
    }
}