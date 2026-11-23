package com.vince.pos.identity;

import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private RoleRepository roleRepository;
    @InjectMocks private UserService userService;

    @Test
    void aUserCannotBeCreatedWithARoleThatDoesNotExist() {
        User user = new User();
        user.setUsername("jane");
        user.setPassword("longenough1");
        user.setRole("NOPE");
        when(roleRepository.existsById("NOPE")).thenReturn(false);

        assertThatThrownBy(() -> userService.create(user))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("role");
    }

    @Test
    void updatingWithoutAPasswordKeepsTheCurrentOne() {
        User existing = new User();
        existing.setUsername("jane");
        existing.setPassword("OLDHASH");
        existing.setRole("CASHIER");
        when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(roleRepository.existsById("CASHIER")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        User edit = new User();
        edit.setUsername("jane");
        edit.setRole("CASHIER");   // no password sent

        User result = userService.update(1L, edit);

        assertThat(result.getPassword()).isEqualTo("OLDHASH");
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void updatingToAnUnknownRoleIsRefused() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(new User()));
        when(roleRepository.existsById("NOPE")).thenReturn(false);

        User edit = new User();
        edit.setUsername("jane");
        edit.setRole("NOPE");

        assertThatThrownBy(() -> userService.update(1L, edit))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("role");
    }

    @Test
    void aShortPasswordIsRefusedWhenCreatingAUser() {
        User user = new User();
        user.setUsername("jane");
        user.setPassword("short");
        user.setRole("CASHIER");

        assertThatThrownBy(() -> userService.create(user))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("8 characters");
        verify(userRepository, never()).save(any());
    }

    @Test
    void aShortNewPasswordIsRefusedWhenEditingAUser() {
        User existing = new User();
        existing.setUsername("jane");
        existing.setPassword("OLDHASH");
        existing.setRole("CASHIER");
        when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(roleRepository.existsById("CASHIER")).thenReturn(true);

        User edit = new User();
        edit.setUsername("jane");
        edit.setRole("CASHIER");
        edit.setPassword("short");

        assertThatThrownBy(() -> userService.update(1L, edit))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("8 characters");
        verify(userRepository, never()).save(any());
    }
}