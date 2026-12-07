package com.vince.pos.reporting;

import com.vince.pos.catalog.Product;
import com.vince.pos.inventory.ProductBatch;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
@Transactional
class NextExpiryApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private EntityManager em;

    private Product product() {
        Product p = new Product();
        p.setName("Product " + UUID.randomUUID().toString().substring(0, 8));
        em.persist(p);
        return p;
    }

    private void batch(Product product, int left, LocalDateTime expiry) {
        ProductBatch b = new ProductBatch();
        b.setProduct(product);
        b.setQuantity(10);
        b.setQuantityRemaining(left);
        b.setPurchaseDate(LocalDateTime.now().minusDays(1));
        b.setExpiryDate(expiry);
        em.persist(b);
    }

    @Test
    @WithMockUser(roles = "CASHIER")
    void aCashierGetsTheEarliestExpiryAmongBatchesThatCanStillBeSold() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        Product product = product();
        batch(product, 5, now.minusDays(3));    // already expired: cannot be sold
        batch(product, 0, now.plusDays(10));    // nothing left in it
        batch(product, 5, now.plusDays(60));
        batch(product, 5, now.plusDays(30));    // this is the one a sale takes first
        batch(product, 5, null);                // no expiry date: sorted last
        em.flush();
        em.clear();

        mockMvc.perform(get("/api/stock/next-expiry").param("productId", product.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiryDate", startsWith(now.plusDays(30).toLocalDate().toString())));
    }

    @Test
    @WithMockUser(roles = "CASHIER")
    void aProductWithNoSellableStockHasNoDate() throws Exception {
        Product product = product();
        em.flush();
        em.clear();

        mockMvc.perform(get("/api/stock/next-expiry").param("productId", product.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiryDate").isEmpty());
    }
}