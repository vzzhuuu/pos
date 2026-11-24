package com.vince.pos.identity;

import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CurrentUserServiceTest {

    @Mock private UserRepository userRepository;
    @InjectMocks private CurrentUserService service;

    @AfterEach
    void logOut() {
        SecurityContextHolder.clearContext();
    }

    private void logInAs(String username) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(username, "x", AuthorityUtils.NO_AUTHORITIES));
    }

    @Test
    void returnsTheLoggedInUser() {
        User jane = new User();
        jane.setUsername("jane");
        logInAs("jane");
        when(userRepository.findByUsername("jane")).thenReturn(Optional.of(jane));

        assertThat(service.require()).isSameAs(jane);
    }

    @Test
    void refusesWhenNobodyIsLoggedIn() {
        assertThatThrownBy(() -> service.require())
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("logged in");
    }

    @Test
    void refusesWhenTheAccountWasDeletedWhileTheSessionWasStillAlive() {
        logInAs("ghost");
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.require())
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("logged in");
    }
}