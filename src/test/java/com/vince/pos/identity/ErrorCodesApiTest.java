package com.vince.pos.identity;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
class ErrorCodesApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @WithMockUser(authorities = "MANAGE_PURCHASES")
    void aMissingApprovalIsReportedAsApprovalRequired() throws Exception {
        mockMvc.perform(post("/api/purchases/999/reverse")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"entered twice\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("APPROVAL_REQUIRED"));
    }

    @Test
    @WithMockUser
    void aMissingPermissionIsReportedAsForbidden() throws Exception {
        mockMvc.perform(post("/api/purchases/999/reverse")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"entered twice\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.error").value("You don't have permission to do that"));
    }

    @Test
    void aWrongLoginIs401WithABadCredentialsCode() throws Exception {
        mockMvc.perform(post("/api/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"nobody-here\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));
    }

    @Test
    @WithMockUser(authorities = "MANAGE_PURCHASES")
    void anUnknownApproverIsReportedAsApprovalFailed() throws Exception {
        mockMvc.perform(post("/api/purchases/999/reverse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"entered twice\",\"approval\":{\"username\":\"nobody-here\",\"pin\":\"1234\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("APPROVAL_FAILED"));
    }
}