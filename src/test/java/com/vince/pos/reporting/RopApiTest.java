package com.vince.pos.reporting;

import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.settings.RopMethod;
import com.vince.pos.settings.Settings;
import com.vince.pos.settings.SettingsRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
class RopApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ProductRepository productRepository;
    @Autowired private SettingsRepository settingsRepository;

    private Product savedProduct() {
        Product product = new Product();
        product.setName("Amoxicillin 500");
        product.setLowStockThreshold(12);
        return productRepository.saveAndFlush(product);
    }

    @Test
    @WithMockUser
    @Transactional
    void withTheManualMethodTheTypedNumberComesBack() throws Exception {
        Product product = savedProduct();

        mockMvc.perform(get("/api/products/" + product.getId() + "/rop"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.method").value("MANUAL"))
                .andExpect(jsonPath("$.rop").value(12));
    }

    @Test
    @WithMockUser
    @Transactional
    void withTheMovingAverageAProductWithNoSalesHasARopOfZero() throws Exception {
        Settings settings = settingsRepository.findAll().get(0);
        settings.setRopMethod(RopMethod.MOVING_AVERAGE);
        settingsRepository.saveAndFlush(settings);
        Product product = savedProduct();

        mockMvc.perform(get("/api/products/" + product.getId() + "/rop"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.method").value("MOVING_AVERAGE"))
                .andExpect(jsonPath("$.rop").value(0));
    }
}