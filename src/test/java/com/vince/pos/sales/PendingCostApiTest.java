package com.vince.pos.sales;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
class PendingCostApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @WithMockUser
    void anyLoggedInUserCanSeeWhatIsWaitingForAPurchase() throws Exception {
        mockMvc.perform(get("/api/pending-cost"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void aVisitorWhoIsNotLoggedInIsRefused() throws Exception {
        int status = mockMvc.perform(get("/api/pending-cost")).andReturn().getResponse().getStatus();

        assertThat(status).isNotEqualTo(200);
    }
}