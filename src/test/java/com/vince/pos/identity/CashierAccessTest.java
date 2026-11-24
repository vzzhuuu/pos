package com.vince.pos.identity;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
@WithMockUser(roles = "CASHIER")   // a logged-in cashier with no permissions ticked
class CashierAccessTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void cashierIsRefusedEverythingSensitive() throws Exception {
        String[] forbiddenReads = {
                "/api/purchases", "/api/purchase_items", "/api/users",
                "/api/audit", "/api/stock_adjustments", "/api/product_batches", "/api/sale_adjustments"
        };
        for (String url : forbiddenReads) {
            int code = mockMvc.perform(get(url)).andReturn().getResponse().getStatus();
            assertThat(code).as(url).isEqualTo(403);
        }
        mockMvc.perform(post("/api/products").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/customers/1")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/sales/1/reverse").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void cashierCanStillReachWhatTheCounterNeeds() throws Exception {
        String[] counterReads = {
                "/api/products", "/api/categories", "/api/customers", "/api/settings", "/api/sales", "/api/debts",
                "/api/suppliers"
        };
        for (String url : counterReads) {
            int code = mockMvc.perform(get(url)).andReturn().getResponse().getStatus();
            assertThat(code).as(url).isNotIn(401, 403);
        }
    }

    @Test
    void salesCanNoLongerBeDeletedOrCreatedTheGenericWay() throws Exception {
        mockMvc.perform(delete("/api/sales/1")).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(post("/api/sales").contentType("application/json").content("{}"))
                .andExpect(status().isMethodNotAllowed());
    }
}