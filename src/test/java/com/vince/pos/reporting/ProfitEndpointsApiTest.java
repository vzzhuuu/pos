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

// Anything that shows what the shop pays for stock, or what it earns on it, needs VIEW_COST.
// VIEW_REPORTS alone (sales figures) is not enough.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
class ProfitEndpointsApiTest {

    private static final String RANGE = "?start=2026-01-01T00:00:00&end=2026-12-31T23:59:59";

    @Autowired private MockMvc mockMvc;

    @Test
    @WithMockUser(authorities = "VIEW_REPORTS")
    void profitFiguresAreHiddenFromSomeoneWhoCannotSeeCosts() throws Exception {
        mockMvc.perform(get("/api/reports/profit-by-product" + RANGE)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/analytics/summary" + RANGE)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/analytics/profit-by-category" + RANGE)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/analytics/profit-by-customer" + RANGE)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/analytics/purchase-price-trend?productId=1")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"VIEW_REPORTS", "VIEW_COST"})
    void profitFiguresAreShownToSomeoneWhoCanSeeCosts() throws Exception {
        mockMvc.perform(get("/api/reports/profit-by-product" + RANGE)).andExpect(status().isOk());
        mockMvc.perform(get("/api/analytics/summary" + RANGE)).andExpect(status().isOk());
        mockMvc.perform(get("/api/analytics/profit-by-category" + RANGE)).andExpect(status().isOk());
        mockMvc.perform(get("/api/analytics/profit-by-customer" + RANGE)).andExpect(status().isOk());
        mockMvc.perform(get("/api/analytics/purchase-price-trend?productId=1")).andExpect(status().isOk());
    }
}