package com.vince.pos.shared;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
@WithMockUser(authorities = {"MANAGE_PRODUCTS", "MANAGE_SUPPLIERS"})
class DuplicateNamesApiTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void aCategoryNameCannotBeUsedTwiceEvenWithDifferentCapitals() throws Exception {
        String name = "Cat " + UUID.randomUUID().toString().substring(0, 8);
        mockMvc.perform(post("/api/categories").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"prefix\":\"TST\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/categories").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name.toUpperCase() + "\",\"prefix\":\"TST\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", containsString("category")))
                .andExpect(jsonPath("$.code").value("DUPLICATE"));
    }

    @Test
    void aSupplierNameCannotBeUsedTwice() throws Exception {
        String name = "Supplier " + UUID.randomUUID().toString().substring(0, 8);
        mockMvc.perform(post("/api/suppliers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/suppliers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name.toLowerCase() + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", containsString("supplier")))
                .andExpect(jsonPath("$.code").value("DUPLICATE"));
    }
}