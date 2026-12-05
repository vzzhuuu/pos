package com.vince.pos.backup;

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

// Backups are switched off in the test profile (application-test.properties), so no real pg_dump ever runs here
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
class BackupApiTest {

    @Autowired private MockMvc mockMvc;

    @Test
    @WithMockUser(authorities = "MANAGE_SETTINGS")
    void whoeverManagesSettingsCanSeeTheBackupStatus() throws Exception {
        mockMvc.perform(get("/api/backup/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.stale").value(false))
                .andExpect(jsonPath("$.location").exists());
    }

    @Test
    @WithMockUser(roles = "CASHIER")   // signed in, but without the settings permission
    void aCashierCannotSeeTheBackupStatusOrStartABackup() throws Exception {
        mockMvc.perform(get("/api/backup/status")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/backup/run")).andExpect(status().isForbidden());
    }
}
