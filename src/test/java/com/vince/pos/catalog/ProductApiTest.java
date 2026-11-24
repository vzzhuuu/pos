package com.vince.pos.catalog;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
@Transactional
class ProductApiTest {

    @Autowired private MockMvc mockMvc;

    @Test
    @WithMockUser(authorities = "MANAGE_PRODUCTS")
    void aBrowserCannotChooseTheIdOrTheStockOfANewProduct() throws Exception {
        mockMvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":999999,\"name\":\"Test Panadol\",\"stock\":500,"
                                + "\"priceRetail\":5,\"priceWholesale\":4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", not(999999)))
                .andExpect(jsonPath("$.stock").value(0))
                .andExpect(jsonPath("$.code", startsWith("PRD")));
    }
}