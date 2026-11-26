package com.vince.pos.purchasing;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
class PurchaseCostCorrectionApiTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String BODY = "{\"newBuyPrice\":30.00,\"reason\":\"invoice said 30\"}";

    @Test
    @WithMockUser
    void someoneWithoutPurchasePermissionCannotReachIt() throws Exception {
        mockMvc.perform(post("/api/purchases/999/items/1/cost")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "MANAGE_PURCHASES")
    void aPurchaseUserNeedsAManagersApprovalToCorrectACost() throws Exception {
        mockMvc.perform(post("/api/purchases/999/items/1/cost")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
    }
}