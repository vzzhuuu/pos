package com.vince.pos.purchasing;

import com.vince.pos.partners.Supplier;
import com.vince.pos.partners.SupplierRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles({"local", "test"})
@Transactional
class PurchaseSearchRepositoryTest {

    @Autowired private PurchaseRepository purchaseRepository;
    @Autowired private SupplierRepository supplierRepository;

    private void savePurchase(Supplier supplier, LocalDateTime date) {
        Purchase purchase = new Purchase();
        purchase.setSupplier(supplier);
        purchase.setDate(date);
        purchase.setTotalAmount(BigDecimal.TEN);
        purchaseRepository.save(purchase);
    }

    @Test
    void searchFiltersByMonthAndSupplierAndListsNewestFirst() {
        String name = "Zeta " + UUID.randomUUID().toString().substring(0, 8);
        Supplier supplier = new Supplier();
        supplier.setName(name);
        supplierRepository.save(supplier);
        savePurchase(supplier, LocalDateTime.of(2026, 3, 10, 9, 0));
        savePurchase(supplier, LocalDateTime.of(2026, 3, 20, 9, 0));
        savePurchase(supplier, LocalDateTime.of(2026, 4, 5, 9, 0));

        var march = purchaseRepository.search(false, LocalDateTime.of(2026, 3, 1, 0, 0),
                LocalDateTime.of(2026, 4, 1, 0, 0), name.toLowerCase(), PageRequest.of(0, 10));
        assertThat(march.getContent()).extracting(Purchase::getDate)
                .containsExactly(LocalDateTime.of(2026, 3, 20, 9, 0), LocalDateTime.of(2026, 3, 10, 9, 0));

        var allTime = purchaseRepository.search(true, LocalDateTime.of(1900, 1, 1, 0, 0),
                LocalDateTime.of(3000, 1, 1, 0, 0), name.toLowerCase().substring(0, 6), PageRequest.of(0, 2));
        assertThat(allTime.getTotalElements()).isEqualTo(3);
        assertThat(allTime.getContent()).hasSize(2);   // a page of 2 out of 3

        var nobody = purchaseRepository.search(true, LocalDateTime.of(1900, 1, 1, 0, 0),
                LocalDateTime.of(3000, 1, 1, 0, 0), "no-such-supplier-xyz", PageRequest.of(0, 10));
        assertThat(nobody.getContent()).isEmpty();
    }
}