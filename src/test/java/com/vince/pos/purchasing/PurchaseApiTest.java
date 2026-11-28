package com.vince.pos.purchasing;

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
@WithMockUser(authorities = "MANAGE_PURCHASES")
class PurchaseApiTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void aPurchaseCannotBeCreatedTheGenericWay() throws Exception {
        mockMvc.perform(post("/api/purchases").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void aPastPurchaseCannotBeEdited() throws Exception {
        mockMvc.perform(put("/api/purchases/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void aPastPurchaseCannotBeDeleted() throws Exception {
        mockMvc.perform(delete("/api/purchases/1")).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void theItemsOfAPurchaseCanBeListed() throws Exception {
        mockMvc.perform(get("/api/purchase_items/purchase/1")).andExpect(status().isOk());
    }
}