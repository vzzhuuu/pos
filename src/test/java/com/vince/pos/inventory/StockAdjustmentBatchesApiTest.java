package com.vince.pos.inventory;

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
class StockAdjustmentBatchesApiTest {

    @Autowired private MockMvc mockMvc;

    @Test
    @WithMockUser(authorities = "ADJUST_STOCK")
    void whoCanAdjustStockCanListABatchesOfAProduct() throws Exception {
        mockMvc.perform(get("/api/stock_adjustments/batches").param("productId", "999999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    @WithMockUser(roles = "CASHIER")
    void aCashierCannot() throws Exception {
        mockMvc.perform(get("/api/stock_adjustments/batches").param("productId", "1"))
                .andExpect(status().isForbidden());
    }
}