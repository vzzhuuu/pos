package com.vince.pos.reporting;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
class StockValuationApiTest {

    @Autowired private MockMvc mockMvc;

    @Test
    @WithMockUser(authorities = "VIEW_REPORTS")
    void stockValueAtCostIsHiddenFromSomeoneWhoCannotSeeCosts() throws Exception {
        mockMvc.perform(get("/api/stock/valuation")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"VIEW_REPORTS", "VIEW_COST"})
    void stockValueAtCostIsShownToSomeoneWhoCanSeeCosts() throws Exception {
        mockMvc.perform(get("/api/stock/valuation")).andExpect(status().isOk());
    }
}
