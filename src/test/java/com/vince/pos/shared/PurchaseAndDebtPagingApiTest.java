package com.vince.pos.shared;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
class PurchaseAndDebtPagingApiTest {

    @Autowired private MockMvc mockMvc;

    @Test
    @WithMockUser(authorities = "MANAGE_PURCHASES")
    void purchasesComeBackAsAPageWithTotals() throws Exception {
        mockMvc.perform(get("/api/purchases/search?month=2026-11&q=fresh&page=0&size=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.totalPages").isNumber())
                .andExpect(jsonPath("$.size").value(10));
    }

    @Test
    @WithMockUser(authorities = "MANAGE_PURCHASES")
    void aMonthThatIsNotAMonthIsRefusedOnPurchases() throws Exception {
        mockMvc.perform(get("/api/purchases/search?month=last-week")).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(authorities = "MANAGE_PURCHASES")
    void theListOfEveryPurchaseEverIsGone() throws Exception {
        mockMvc.perform(get("/api/purchases")).andExpect(status().is4xxClientError());
    }

    @Test
    @WithMockUser(roles = "CASHIER")
    void debtsComeBackAsAPageWithTotals() throws Exception {
        mockMvc.perform(get("/api/debts/search?page=0&size=500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    @WithMockUser(roles = "CASHIER")
    void aMonthThatIsNotAMonthIsRefusedOnDebts() throws Exception {
        mockMvc.perform(get("/api/debts/search?month=soon")).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "CASHIER")
    void theListOfEveryDebtEverIsGone() throws Exception {
        mockMvc.perform(get("/api/debts")).andExpect(status().is4xxClientError());
    }
}