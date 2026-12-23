package com.vince.pos.payments.payables;

import com.vince.pos.partners.Supplier;
import com.vince.pos.partners.SupplierRepository;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.purchasing.Purchase;
import com.vince.pos.purchasing.PurchaseRepository;
import com.vince.pos.shared.DocumentStatus;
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
class PayableOpenListTest {

    @Autowired PayableRepository payables;
    @Autowired PurchaseRepository purchases;
    @Autowired SupplierRepository suppliers;

    private void payable(Supplier supplier, String owed, String paid, PaymentStatus status, DocumentStatus purchaseStatus) {
        Purchase purchase = new Purchase(null, supplier, null, new BigDecimal(owed), LocalDateTime.now());
        purchase.setStatus(purchaseStatus);
        purchase = purchases.save(purchase);

        Payable p = new Payable();
        p.setPurchase(purchase);
        p.setSupplier(supplier);
        p.setAmountOwed(new BigDecimal(owed));
        p.setAmountPaid(new BigDecimal(paid));
        p.setPaymentStatus(status);
        payables.saveAndFlush(p);
    }

    private OpenSupplierDTO totalFor(Supplier supplier) {
        List<OpenSupplierDTO> all = payables.openTotalsBySupplier(PaymentStatus.SETTLED, DocumentStatus.POSTED);
        return all.stream().filter(o -> o.supplierId().equals(supplier.getId())).findFirst().orElse(null);
    }

    @Test
    void totalsAddUpWhatIsLeftAndSkipSettledAndReversed() {
        Supplier a = suppliers.save(new Supplier(null, "Open List Supplier A", "1", "x"));
        Supplier b = suppliers.save(new Supplier(null, "Open List Supplier B", "1", "x"));
        payable(a, "100.00", "0.00", PaymentStatus.PENDING, DocumentStatus.POSTED);
        payable(a, "200.00", "50.00", PaymentStatus.PARTIAL, DocumentStatus.POSTED);     // 150 left
        payable(a, "70.00", "70.00", PaymentStatus.SETTLED, DocumentStatus.POSTED);      // paid: not listed
        payable(a, "999.00", "0.00", PaymentStatus.PENDING, DocumentStatus.REVERSED);    // reversed: not listed
        payable(b, "40.00", "0.00", PaymentStatus.PENDING, DocumentStatus.POSTED);

        OpenSupplierDTO totalA = totalFor(a);
        assertThat(totalA.remaining()).isEqualByComparingTo("250.00");
        assertThat(totalA.invoices()).isEqualTo(2);
        assertThat(totalFor(b).remaining()).isEqualByComparingTo("40.00");
    }

    @Test
    void aSupplierWithNothingLeftToPayIsNotListed() {
        Supplier c = suppliers.save(new Supplier(null, "Open List Supplier C", "1", "x"));
        payable(c, "70.00", "70.00", PaymentStatus.SETTLED, DocumentStatus.POSTED);

        assertThat(totalFor(c)).isNull();
    }
}