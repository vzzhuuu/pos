package com.vince.pos.identity;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
@Transactional
class LoginApiTest {

    private static final String PASSWORD = "correct-pass-1";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    // Each test uses its own username, because the throttle remembers names between tests
    private void createUser(String username) {
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setRole("CASHIER");
        userRepository.save(user);
    }

    private MockHttpServletRequestBuilder loginAs(String username, String password) {
        return post("/api/users/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}");
    }

    private void wrongPasswords(String username, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            mockMvc.perform(loginAs(username, "wrong")).andExpect(status().is4xxClientError());
        }
    }

    private static RequestPostProcessor fromTheOtherComputer() {
        return request -> {
            request.setRemoteAddr("10.0.0.5");
            return request;
        };
    }


    @Test
    void theRightPasswordLogsInAndTheResponseHasNoPassword() throws Exception {
        createUser("login_ok");

        mockMvc.perform(loginAs("login_ok", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("login_ok"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void afterFiveWrongPasswordsEvenTheRightOneIsRefused() throws Exception {
        createUser("login_lock");
        wrongPasswords("login_lock", 5);

        mockMvc.perform(loginAs("login_lock", PASSWORD)).andExpect(status().is4xxClientError());
    }

    @Test
    void aSuccessfulLoginWipesEarlierWrongAttempts() throws Exception {
        createUser("login_reset");
        wrongPasswords("login_reset", 4);
        mockMvc.perform(loginAs("login_reset", PASSWORD)).andExpect(status().isOk());

        wrongPasswords("login_reset", 4);   // would be the 8th failure overall if nothing reset

        mockMvc.perform(loginAs("login_reset", PASSWORD)).andExpect(status().isOk());
    }

    @Test
    void loggingInGivesTheSessionANewId() throws Exception {
        createUser("login_session");
        MockHttpSession session = new MockHttpSession();
        String idBefore = session.getId();

        mockMvc.perform(loginAs("login_session", PASSWORD).session(session)).andExpect(status().isOk());

        assertThat(session.getId()).isNotEqualTo(idBefore);
    }

    @Test
    void failuresFromOneComputerDoNotLockTheRealUserOutOnAnother() throws Exception {
        createUser("login_other_pc");
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(loginAs("login_other_pc", "wrong").with(fromTheOtherComputer()))
                    .andExpect(status().is4xxClientError());
        }
        // that computer is now locked out, even with the right password...
        mockMvc.perform(loginAs("login_other_pc", PASSWORD).with(fromTheOtherComputer()))
                .andExpect(status().is4xxClientError());
        // ...but the real user, on their own computer, can still sign in
        mockMvc.perform(loginAs("login_other_pc", PASSWORD)).andExpect(status().isOk());
    }
}