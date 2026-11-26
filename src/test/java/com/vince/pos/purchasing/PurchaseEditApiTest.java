package com.vince.pos.purchasing;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
class PurchaseEditApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @WithMockUser
    void editingAPurchaseNeedsPurchasePermission() throws Exception {
        mockMvc.perform(put("/api/purchases/999/header")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplierId\":2,\"reason\":\"fix\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser
    void correctingAnExpiryNeedsPurchasePermission() throws Exception {
        mockMvc.perform(put("/api/purchases/999/items/1/expiry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expiryDate\":\"2027-06-01T00:00:00\",\"reason\":\"fix\"}"))
                .andExpect(status().isForbidden());
    }
}