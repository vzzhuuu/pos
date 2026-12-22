package com.vince.pos.payments.payables;

import com.vince.pos.partners.Supplier;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.payments.PaymentTerm;
import com.vince.pos.purchasing.Purchase;
import com.vince.pos.purchasing.PurchasePosted;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles({"local", "test"})
@Transactional
class PayableListenerTest {

    @Autowired private ApplicationEventPublisher events;
    @Autowired private PayableRepository payables;
    @Autowired private EntityManager em;

    private final LocalDateTime date = LocalDateTime.of(2026, 12, 1, 9, 0);

    @Test
    void aPostedPurchaseOnCreditGetsAPayableThroughTheRealEventSystem() {
        Purchase purchase = purchase("60.00");

        events.publishEvent(new PurchasePosted(purchase.getId(), purchase.getSupplier().getId(),
                new BigDecimal("60.00"), PaymentTerm.WEEKLY, date));
        em.flush();
        em.clear();

        Payable payable = payables.findByPurchaseId(purchase.getId()).orElseThrow();
        assertThat(payable.getAmountOwed()).isEqualByComparingTo("60.00");
        assertThat(payable.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(payable.getDueDate()).isEqualTo(date.plusDays(7));
    }

    @Test
    void aPurchasePaidAtDeliveryGetsNone() {
        Purchase purchase = purchase("60.00");

        events.publishEvent(new PurchasePosted(purchase.getId(), purchase.getSupplier().getId(),
                new BigDecimal("60.00"), PaymentTerm.COD, date));
        em.flush();
        em.clear();

        assertThat(payables.findByPurchaseId(purchase.getId())).isEmpty();
    }

    private Purchase purchase(String total) {
        Supplier supplier = new Supplier();
        supplier.setName("Sumber Farma");
        em.persist(supplier);

        Purchase purchase = new Purchase();
        purchase.setSupplier(supplier);
        purchase.setTotalAmount(new BigDecimal(total));
        purchase.setDate(date);
        em.persist(purchase);
        return purchase;
    }
}