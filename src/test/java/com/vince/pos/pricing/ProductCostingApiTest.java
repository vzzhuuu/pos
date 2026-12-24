package com.vince.pos.pricing;

import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
class ProductCostingApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ProductRepository productRepository;

    @Test
    @WithMockUser(authorities = "MANAGE_PRODUCTS")
    void costIsHiddenFromSomeoneWhoCannotSeeCosts() throws Exception {
        mockMvc.perform(get("/api/products/1/costing")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "VIEW_COST")
    @Transactional
    void someoneWhoCanSeeCostsGetsTheNumbers() throws Exception {
        Product product = new Product();
        product.setName("Amoxicillin 500");
        product.setPriceRetail(new BigDecimal("4600.00"));
        product.setHnaPpn(new BigDecimal("4000.00"));
        Product saved = productRepository.saveAndFlush(product);

        mockMvc.perform(get("/api/products/" + saved.getId() + "/costing"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(saved.getId().intValue()))
                .andExpect(jsonPath("$.hppMethod").value("FIFO"))
                .andExpect(jsonPath("$.hnaPpn").value(4000.0));
    }
}