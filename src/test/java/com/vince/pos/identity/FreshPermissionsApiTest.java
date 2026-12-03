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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// No @Transactional here on purpose: the role and user must really be saved, because the filter
// reads them in its own database call, just as it does for a real request.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
class FreshPermissionsApiTest {

    private static final String PASSWORD = "Sup3r-secret-pw";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private Role role;
    private User user;

    @BeforeEach
    void createARoleAndAUserWithIt() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        role = new Role();
        role.setName("TEMP_" + suffix.toUpperCase());
        role.setDescription("temporary test role");
        role.setPermissions(new HashSet<>(Set.of(Permission.VIEW_AUDIT_LOG)));
        roleRepository.save(role);

        user = new User();
        user.setUsername("fresh_" + suffix);
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setRole(role.getName());
        userRepository.save(user);
    }

    @AfterEach
    void cleanUp() {
        userRepository.findByUsername(user.getUsername()).ifPresent(userRepository::delete);
        roleRepository.deleteById(role.getName());
    }

    private MockHttpSession signIn() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + user.getUsername() + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    void aPermissionRemovedFromTheRoleStopsWorkingOnTheNextRequestOfTheSameSession() throws Exception {
        MockHttpSession session = signIn();
        mockMvc.perform(get("/api/audit").session(session)).andExpect(status().isOk());

        role.getPermissions().clear();
        roleRepository.save(role);

        mockMvc.perform(get("/api/audit").session(session)).andExpect(status().isForbidden());
    }

    @Test
    void aUserDeletedWhileSignedInIsSignedOutOnTheirNextRequest() throws Exception {
        MockHttpSession session = signIn();
        mockMvc.perform(get("/api/me").session(session)).andExpect(status().isOk());

        userRepository.delete(user);

        mockMvc.perform(get("/api/me").session(session)).andExpect(status().isUnauthorized());
    }
}