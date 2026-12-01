package com.vince.pos.sales;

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
@WithMockUser(roles = "CASHIER")
class SalesPagingApiTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void salesComeBackAsAPageWithTotals() throws Exception {
        mockMvc.perform(get("/api/sales/search?month=2026-11&q=smith&page=0&size=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.totalElements").isNumber())
                .andExpect(jsonPath("$.totalPages").isNumber())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10));
    }

    @Test
    void aHugePageSizeIsCappedAtOneHundred() throws Exception {
        mockMvc.perform(get("/api/sales/search?size=100000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void aMonthThatIsNotAMonthIsRefused() throws Exception {
        mockMvc.perform(get("/api/sales/search?month=november"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anUnknownSaleCodeSaysSoInsteadOfCrashing() throws Exception {
        mockMvc.perform(get("/api/sales/by-code/20000101-9999"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("No sale found with code 20000101-9999"));
    }

    @Test
    void theLinesOfOneSaleCanBeListed() throws Exception {
        mockMvc.perform(get("/api/sale_items/sale/1")).andExpect(status().isOk());
    }

    @Test
    void theListOfEverySaleLineEverIsGone() throws Exception {
        mockMvc.perform(get("/api/sale_items")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/sales")).andExpect(status().isNotFound());
    }
}