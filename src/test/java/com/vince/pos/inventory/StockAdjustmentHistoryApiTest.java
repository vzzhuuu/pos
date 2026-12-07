package com.vince.pos.inventory;

import com.vince.pos.catalog.Product;
import com.vince.pos.identity.User;
import com.vince.pos.partners.Supplier;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
@Transactional
class StockAdjustmentHistoryApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private EntityManager em;

    private void adjustment(Product product, ProductBatch batch, User user,
                            int change, String reason, String note, LocalDateTime date) {
        StockAdjustment a = new StockAdjustment();
        a.setProduct(product);
        a.setBatch(batch);
        a.setUser(user);
        a.setQuantityChange(change);
        a.setReason(reason);
        a.setNote(note);
        a.setDate(date);
        em.persist(a);
    }

    private Product product(String name) {
        Product p = new Product();
        p.setName(name);
        em.persist(p);
        return p;
    }

    @Test
    @WithMockUser(authorities = "ADJUST_STOCK")
    void historyListsOneProductsAdjustmentsNewestFirstWithoutCosts() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);

        User user = new User();
        user.setUsername("clerk-" + tag);
        user.setPassword("not-a-real-password-hash");
        user.setRole("CASHIER");
        em.persist(user);

        Supplier supplier = new Supplier();
        supplier.setName("Supplier " + tag);
        em.persist(supplier);

        Product product = product("Product " + tag);
        Product other = product("Other " + tag);

        ProductBatch batch = new ProductBatch();
        batch.setProduct(product);
        batch.setSupplier(supplier);
        batch.setQuantity(10);
        batch.setQuantityRemaining(7);
        batch.setBuyPrice(new BigDecimal("5.00"));
        batch.setPurchaseDate(LocalDateTime.of(2026, 11, 1, 9, 0));
        em.persist(batch);

        adjustment(product, batch, user, -2, "DAMAGED", "Dropped", LocalDateTime.of(2026, 12, 1, 10, 0));
        adjustment(product, batch, user, 4, "FOUND", "Behind the shelf", LocalDateTime.of(2026, 12, 2, 10, 0));
        adjustment(product, batch, user, -1, "LOST", null, LocalDateTime.of(2026, 12, 3, 10, 0));
        adjustment(other, null, user, -9, "LOST", null, LocalDateTime.of(2026, 12, 4, 10, 0));

        // Forget what this test created, so the history has to load it all again like a real request
        em.flush();
        em.clear();

        mockMvc.perform(get("/api/stock_adjustments/history").param("productId", String.valueOf(product.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].quantityChange").value(-1))
                .andExpect(jsonPath("$.content[0].reason").value("LOST"))
                .andExpect(jsonPath("$.content[0].username").value("clerk-" + tag))
                .andExpect(jsonPath("$.content[0].supplierName").value("Supplier " + tag))
                .andExpect(jsonPath("$.content[0].buyPrice").doesNotExist())
                .andExpect(jsonPath("$.content[1].quantityChange").value(4))
                .andExpect(jsonPath("$.content[1].note").value("Behind the shelf"))
                .andExpect(jsonPath("$.content[2].quantityChange").value(-2));

        // The second page of two holds the oldest one
        mockMvc.perform(get("/api/stock_adjustments/history")
                        .param("productId", String.valueOf(product.getId()))
                        .param("size", "2").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].quantityChange").value(-2));
    }

    @Test
    @WithMockUser(roles = "CASHIER")
    void aCashierCannotReadTheHistory() throws Exception {
        mockMvc.perform(get("/api/stock_adjustments/history").param("productId", "1"))
                .andExpect(status().isForbidden());
    }
}