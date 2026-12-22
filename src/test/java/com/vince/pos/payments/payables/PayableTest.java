package com.vince.pos.payments.payables;

import com.vince.pos.partners.Supplier;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.purchasing.Purchase;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles({"local", "test"})
class PayableTest {

    @Autowired private PayableRepository payables;
    @Autowired private EntityManager em;

    @Test
    void onlyUnpaidInvoicesOnPurchasesThatStillCountAreListedOldestFirst() {
        Supplier sumber = supplier("Sumber Farma");
        Supplier kimia = supplier("Kimia Jaya");
        payable(sumber, purchase(sumber, 20, DocumentStatus.POSTED), "50.00", "20.00", PaymentStatus.PARTIAL);
        payable(sumber, purchase(sumber, 1, DocumentStatus.POSTED), "100.00", "0.00", PaymentStatus.PENDING);
        payable(sumber, purchase(sumber, 5, DocumentStatus.POSTED), "30.00", "30.00", PaymentStatus.SETTLED);
        payable(sumber, purchase(sumber, 6, DocumentStatus.REVERSED), "40.00", "0.00", PaymentStatus.PENDING);
        payable(kimia, purchase(kimia, 7, DocumentStatus.POSTED), "10.00", "0.00", PaymentStatus.PENDING);
        em.flush();
        em.clear();

        List<Payable> open = payables.findOpenForSupplier(sumber.getId(), PaymentStatus.SETTLED, DocumentStatus.POSTED);

        assertThat(open).extracting(p -> p.getAmountOwed().toPlainString()).containsExactly("100.00", "50.00");
    }

    @Test
    void aPayableIsFoundByItsPurchase() {
        Supplier sumber = supplier("Sumber Farma");
        Purchase purchase = purchase(sumber, 2, DocumentStatus.POSTED);
        payable(sumber, purchase, "75.00", "0.00", PaymentStatus.PENDING);
        em.flush();
        em.clear();

        assertThat(payables.findByPurchaseId(purchase.getId())).isPresent();
        assertThat(payables.findByPurchaseId(-1L)).isEmpty();
    }

    @Test
    void moreCannotBePaidThanIsOwed() {
        Supplier sumber = supplier("Sumber Farma");
        assertThatThrownBy(() -> {
            payable(sumber, purchase(sumber, 3, DocumentStatus.POSTED), "50.00", "60.00", PaymentStatus.PARTIAL);
            em.flush();
        }).hasRootCauseInstanceOf(java.sql.SQLException.class);   // the database refuses it
    }

    @Test
    void aPurchaseHasOnlyOnePayable() {
        Supplier sumber = supplier("Sumber Farma");
        Purchase purchase = purchase(sumber, 4, DocumentStatus.POSTED);
        assertThatThrownBy(() -> {
            payable(sumber, purchase, "50.00", "0.00", PaymentStatus.PENDING);
            payable(sumber, purchase, "50.00", "0.00", PaymentStatus.PENDING);
            em.flush();
        }).hasRootCauseInstanceOf(java.sql.SQLException.class);
    }

    private Supplier supplier(String name) {
        Supplier supplier = new Supplier();
        supplier.setName(name);
        em.persist(supplier);
        return supplier;
    }

    private Purchase purchase(Supplier supplier, int day, DocumentStatus status) {
        Purchase purchase = new Purchase();
        purchase.setSupplier(supplier);
        purchase.setDate(LocalDateTime.of(2026, 11, day, 9, 0));
        purchase.setStatus(status);
        em.persist(purchase);
        return purchase;
    }

    private void payable(Supplier supplier, Purchase purchase, String owed, String paid, PaymentStatus status) {
        Payable payable = new Payable();
        payable.setPurchase(purchase);
        payable.setSupplier(supplier);
        payable.setAmountOwed(new BigDecimal(owed));
        payable.setAmountPaid(new BigDecimal(paid));
        payable.setPaymentStatus(status);
        em.persist(payable);
    }
}