package com.vince.pos.inventory;

import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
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
class ProductBatchHppQueriesTest {

    @Autowired private ProductRepository productRepository;
    @Autowired private ProductBatchRepository batchRepository;

    private Product savedProduct() {
        Product product = new Product();
        product.setName("Amoxicillin 500");
        return productRepository.saveAndFlush(product);
    }

    private ProductBatch savedBatch(Product product, LocalDateTime purchased, int remaining, String price) {
        ProductBatch batch = new ProductBatch();
        batch.setProduct(product);
        batch.setPurchaseDate(purchased);
        batch.setQuantity(10);
        batch.setQuantityRemaining(remaining);
        batch.setBuyPrice(new BigDecimal(price));
        return batchRepository.saveAndFlush(batch);
    }

    @Test
    void inStockBatchesComeOldestFirstAndSoldOutOnesAreLeftOut() {
        Product product = savedProduct();
        LocalDateTime jan = LocalDateTime.of(2026, 1, 1, 9, 0);
        LocalDateTime feb = LocalDateTime.of(2026, 2, 1, 9, 0);
        ProductBatch second = savedBatch(product, feb, 10, "4050");
        ProductBatch first = savedBatch(product, jan, 4, "3800");
        ProductBatch sameMomentLater = savedBatch(product, feb, 5, "4060");
        savedBatch(product, LocalDateTime.of(2026, 3, 1, 9, 0), 0, "4100");   // sold out

        List<ProductBatch> found = batchRepository
                .findByProductIdAndQuantityRemainingGreaterThanOrderByPurchaseDateAscIdAsc(product.getId(), 0);

        assertThat(found).extracting(ProductBatch::getId)
                .containsExactly(first.getId(), second.getId(), sameMomentLater.getId());
    }

    @Test
    void theLastPurchaseIsTheLatestEvenIfSoldOut() {
        Product product = savedProduct();
        savedBatch(product, LocalDateTime.of(2026, 1, 1, 9, 0), 4, "3800");
        ProductBatch latest = savedBatch(product, LocalDateTime.of(2026, 3, 1, 9, 0), 0, "4100");

        assertThat(batchRepository.findFirstByProductIdOrderByPurchaseDateDescIdDesc(product.getId()))
                .hasValueSatisfying(batch -> assertThat(batch.getId()).isEqualTo(latest.getId()));
    }
}