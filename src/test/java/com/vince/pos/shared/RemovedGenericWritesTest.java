package com.vince.pos.shared;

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
@WithMockUser(authorities = {"MANAGE_PURCHASES", "MANAGE_PRODUCTS"})
class RemovedGenericWritesTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void purchaseItemsCannotBeCreatedTheGenericWay() throws Exception {
        mockMvc.perform(post("/api/purchase_items").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void purchaseItemsCannotBeEdited() throws Exception {
        mockMvc.perform(put("/api/purchase_items/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void purchaseItemsCannotBeDeleted() throws Exception {
        mockMvc.perform(delete("/api/purchase_items/1")).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void batchesCannotBeCreatedTheGenericWay() throws Exception {
        mockMvc.perform(post("/api/product_batches").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void aBatchQuantityCannotBeEditedDirectly() throws Exception {
        mockMvc.perform(put("/api/product_batches/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantityRemaining\":9999}"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void batchesCannotBeDeleted() throws Exception {
        mockMvc.perform(delete("/api/product_batches/1")).andExpect(status().isMethodNotAllowed());
    }
}