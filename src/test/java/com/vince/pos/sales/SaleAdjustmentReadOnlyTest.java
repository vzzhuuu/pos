package com.vince.pos.sales;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
@WithMockUser(authorities = "VIEW_AUDIT_LOG")
class SaleAdjustmentReadOnlyTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void theAdjustmentHistoryCanBeReadButNeverWrittenByHand() throws Exception {
        mockMvc.perform(get("/api/sale_adjustments")).andExpect(status().isOk());
        mockMvc.perform(post("/api/sale_adjustments").contentType("application/json").content("{}"))
                .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(put("/api/sale_adjustments/1").contentType("application/json").content("{}"))
                .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(delete("/api/sale_adjustments/1")).andExpect(status().isMethodNotAllowed());
    }
}