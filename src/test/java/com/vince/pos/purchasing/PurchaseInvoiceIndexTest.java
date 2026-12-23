package com.vince.pos.purchasing;

import com.vince.pos.partners.Supplier;
import com.vince.pos.partners.SupplierRepository;
import com.vince.pos.shared.DocumentStatus;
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
class PurchaseInvoiceIndexTest {

    @Autowired PurchaseRepository purchases;
    @Autowired SupplierRepository suppliers;

    private Purchase purchase(Supplier supplier, String invoice, DocumentStatus status) {
        Purchase p = new Purchase(null, supplier, null, new BigDecimal("10.00"), LocalDateTime.now());
        p.setSupplierInvoiceNumber(invoice);
        p.setStatus(status);
        return purchases.saveAndFlush(p);
    }

    @Test
    void theSameInvoiceNumberTwiceForOneSupplierIsRefusedEvenInAnotherCase() {
        Supplier s = suppliers.save(new Supplier(null, "Invoice Index Supplier A", "1", "x"));
        purchase(s, "SI-100", DocumentStatus.POSTED);

        assertThatThrownBy(() -> purchase(s, "si-100", DocumentStatus.POSTED))
                .hasRootCauseInstanceOf(java.sql.SQLException.class);
    }

    @Test
    void aReversedInvoiceCanBeEnteredAgainAndOtherSuppliersDoNotClash() {
        Supplier a = suppliers.save(new Supplier(null, "Invoice Index Supplier B", "1", "x"));
        Supplier b = suppliers.save(new Supplier(null, "Invoice Index Supplier C", "1", "x"));
        purchase(a, "SI-200", DocumentStatus.REVERSED);
        purchase(a, "SI-200", DocumentStatus.POSTED);      // re-entered after the reversal
        purchase(b, "SI-200", DocumentStatus.POSTED);      // same number, another supplier

        assertThat(purchases.existsBySupplierIdAndSupplierInvoiceNumberIgnoreCaseAndStatusNot(
                a.getId(), "si-200", DocumentStatus.REVERSED)).isTrue();
    }

    @Test
    void purchasesWithoutAnInvoiceNumberNeverClash() {
        Supplier s = suppliers.save(new Supplier(null, "Invoice Index Supplier D", "1", "x"));
        purchase(s, null, DocumentStatus.POSTED);
        purchase(s, null, DocumentStatus.POSTED);

        assertThat(purchases.existsBySupplierIdAndSupplierInvoiceNumberIgnoreCaseAndStatusNot(
                s.getId(), "anything", DocumentStatus.REVERSED)).isFalse();
    }
}