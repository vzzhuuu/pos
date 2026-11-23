package com.vince.pos.inventory;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
class StockAdjustmentApiTest {

    @Autowired private MockMvc mockMvc;

    @Test
    @WithMockUser(roles = "CASHIER")
    void aCashierCannotAdjustStock() throws Exception {
        mockMvc.perform(post("/api/stock_adjustments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"batchId\":1,\"quantityChange\":-1,\"reason\":\"DAMAGED\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "ADJUST_STOCK")
    void aPastAdjustmentCanNoLongerBeEdited() throws Exception {
        mockMvc.perform(put("/api/stock_adjustments/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    @WithMockUser(authorities = "ADJUST_STOCK")
    void aPastAdjustmentCanNoLongerBeDeleted() throws Exception {
        mockMvc.perform(delete("/api/stock_adjustments/1")).andExpect(status().isMethodNotAllowed());
    }
}