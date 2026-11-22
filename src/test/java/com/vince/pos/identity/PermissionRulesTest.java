package com.vince.pos.identity;

import com.vince.pos.sales.SaleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
class PermissionRulesTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private SaleService saleService;

    @Test
    @WithMockUser(authorities = "SALE_RETURN")
    void aUserWithoutTheReversePermissionIsRefused() throws Exception {
        mockMvc.perform(post("/api/sales/1/reverse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"test\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "SALE_REVERSE")
    void aUserWithTheReversePermissionGetsThrough() throws Exception {
        mockMvc.perform(post("/api/sales/1/reverse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"test\"}"))
                .andExpect(status().isOk());
    }
}