package com.vince.pos.inventory;

import com.vince.pos.catalog.Product;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles({"local", "test"})
class ProductBatchRepositoryTest {

    @Autowired private ProductBatchRepository batchRepository;
    @Autowired private TestEntityManager em;

    private ProductBatch batch(Product product, int remaining, LocalDateTime expiry) {
        ProductBatch b = new ProductBatch();
        b.setProduct(product);
        b.setQuantity(remaining);
        b.setQuantityRemaining(remaining);
        b.setBuyPrice(new BigDecimal("1.00"));
        b.setPurchaseDate(LocalDateTime.now());
        b.setExpiryDate(expiry);
        return em.persist(b);
    }

    @Test
    void sellableBatchesAreEarliestExpiryFirstAndSkipExpiredAndEmpty() {
        Product product = new Product();
        product.setName("Cola");
        em.persist(product);
        LocalDateTime now = LocalDateTime.now();

        batch(product, 10, now.minusDays(1));                       // expired
        ProductBatch later = batch(product, 5, now.plusDays(60));
        ProductBatch soon = batch(product, 5, now.plusDays(10));
        ProductBatch noExpiry = batch(product, 5, null);
        batch(product, 0, now.plusDays(5));                         // empty

        List<ProductBatch> result = batchRepository.findSellableBatchesFefo(product.getId(), now);

        assertThat(result).extracting(ProductBatch::getId)
                .containsExactly(soon.getId(), later.getId(), noExpiry.getId());
    }
}