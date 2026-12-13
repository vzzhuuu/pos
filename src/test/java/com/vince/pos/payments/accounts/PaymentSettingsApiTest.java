package com.vince.pos.payments.accounts;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
@Transactional
class PaymentSettingsApiTest {

    @Autowired private MockMvc mockMvc;

    @Test
    @WithMockUser(roles = "CASHIER")
    void aCashierSeesTheStartingMethods() throws Exception {
        mockMvc.perform(get("/api/payment-methods"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[?(@.code=='BANK_TRANSFER')].needsAccount").value(contains(true)));
    }

    @Test
    @WithMockUser(roles = "CASHIER")
    void aCashierCannotAddOrChangeShopAccounts() throws Exception {
        mockMvc.perform(post("/api/payment-accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"BCA main\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/payment-accounts/all"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "MANAGE_SETTINGS")
    void onlyOneAccountIsTheMainOne() throws Exception {
        mockMvc.perform(post("/api/payment-accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"BCA main\",\"bankName\":\"BCA\",\"accountNumber\":\"123\",\"primary\":true}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/payment-accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Mandiri\",\"bankName\":\"Mandiri\",\"primary\":true}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/payment-accounts/all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[?(@.primary==true)]", hasSize(1)))
                .andExpect(jsonPath("$[?(@.primary==true)].name").value(contains("Mandiri")));
    }

    @Test
    @WithMockUser(authorities = "MANAGE_SETTINGS")
    void aSwitchedOffAccountDisappearsFromThePickListButNotFromSettings() throws Exception {
        String body = mockMvc.perform(post("/api/payment-accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Old account\",\"primary\":true}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String id = body.replaceAll(".*\"id\":(\\d+).*", "$1");

        mockMvc.perform(put("/api/payment-accounts/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Old account\",\"active\":false,\"primary\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.primary").value(false));   // a switched-off account can't be the main one

        mockMvc.perform(get("/api/payment-accounts")).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/payment-accounts/all")).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    @WithMockUser(authorities = "MANAGE_SETTINGS")
    void anAccountNeedsAName() throws Exception {
        mockMvc.perform(post("/api/payment-accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }
}