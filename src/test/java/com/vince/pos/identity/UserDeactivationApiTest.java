package com.vince.pos.identity;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// No @Transactional on purpose: the filter and the login read the user in their own database calls,
// so the user must really be saved, just as in a real request.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
class UserDeactivationApiTest {

    private static final String PASSWORD = "Sup3r-secret-pw";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private User staff;

    @BeforeEach
    void createAStaffMember() {
        staff = new User();
        staff.setUsername("staff_" + UUID.randomUUID().toString().substring(0, 8));
        staff.setPassword(passwordEncoder.encode(PASSWORD));
        staff.setRole("CASHIER");
        userRepository.save(staff);
    }

    @AfterEach
    void cleanUp() {
        userRepository.findByUsername(staff.getUsername()).ifPresent(userRepository::delete);
    }

    private String loginBody() {
        return "{\"username\":\"" + staff.getUsername() + "\",\"password\":\"" + PASSWORD + "\"}";
    }

    @Test
    @WithMockUser(username = "boss", authorities = "MANAGE_USERS")
    void aDeactivatedUserCanNoLongerLogIn() throws Exception {
        mockMvc.perform(put("/api/users/" + staff.getId() + "/deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(post("/api/users/login").contentType(MediaType.APPLICATION_JSON).content(loginBody()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));
    }

    @Test
    @WithMockUser(username = "boss", authorities = "MANAGE_USERS")
    void aReactivatedUserCanLogInAgain() throws Exception {
        mockMvc.perform(put("/api/users/" + staff.getId() + "/deactivate")).andExpect(status().isOk());
        mockMvc.perform(put("/api/users/" + staff.getId() + "/reactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(post("/api/users/login").contentType(MediaType.APPLICATION_JSON).content(loginBody()))
                .andExpect(status().isOk());
    }

    @Test
    void aUserDeactivatedWhileSignedInIsSignedOutOnTheirNextRequest() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/users/login")
                        .contentType(MediaType.APPLICATION_JSON).content(loginBody()))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        mockMvc.perform(get("/api/me").session(session)).andExpect(status().isOk());

        staff.setActive(false);
        userRepository.save(staff);

        mockMvc.perform(get("/api/me").session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "CASHIER")   // signed in, but without the manage-users permission
    void deactivatingNeedsThePermissionToManageUsers() throws Exception {
        mockMvc.perform(put("/api/users/" + staff.getId() + "/deactivate"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "boss", authorities = "MANAGE_USERS")
    void deactivatingAUserThatDoesNotExistIsA404() throws Exception {
        mockMvc.perform(put("/api/users/999999999/deactivate"))
                .andExpect(status().isNotFound());
    }
}