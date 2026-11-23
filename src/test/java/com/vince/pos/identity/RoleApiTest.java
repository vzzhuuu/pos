package com.vince.pos.identity;

import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
class RoleApiTest {

    @Autowired private MockMvc mockMvc;

    @Test
    @WithMockUser(roles = "CASHIER")
    void cashiersCannotSeeOrChangeRoles() throws Exception {
        mockMvc.perform(get("/api/roles")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "MANAGE_USERS")
    void aUserManagerSeesTheRolesWithTheirNames() throws Exception {
        mockMvc.perform(get("/api/roles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name=='ADMIN')]").exists())
                .andExpect(jsonPath("$[?(@.name=='CASHIER')]").exists());
    }

    @Test
    @WithMockUser(authorities = "MANAGE_USERS")
    void thePermissionListIsAvailableForTheTickBoxes() throws Exception {
        mockMvc.perform(get("/api/roles/permissions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@=='SALE_RETURN')]").exists());
    }

    @Test
    @WithMockUser(authorities = "MANAGE_USERS")
    @Transactional
    void creatingARoleWorksEndToEnd() throws Exception {
        mockMvc.perform(post("/api/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"tester role\",\"description\":\"x\",\"permissions\":[\"SALE_RETURN\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("TESTER_ROLE"));
    }
}