package com.vince.pos.identity;

import com.vince.pos.security.SetupService;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SetupServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @InjectMocks private SetupService setupService;

    @Test
    void anEmptyInstallNeedsSetup() {
        when(userRepository.count()).thenReturn(0L);
        assertThat(setupService.needsSetup()).isTrue();
    }

    @Test
    void theFirstAdminGetsTheAdminRoleAndAHashedPassword() {
        when(userRepository.count()).thenReturn(0L);
        when(passwordEncoder.encode("longenough1")).thenReturn("HASHED");
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        User admin = setupService.createFirstAdmin("  owner ", "longenough1");

        assertThat(admin.getUsername()).isEqualTo("owner");
        assertThat(admin.getRole()).isEqualTo("ADMIN");
        assertThat(admin.getPassword()).isEqualTo("HASHED");
    }

    @Test
    void setupIsRefusedOnceAnyUserExists() {
        when(userRepository.count()).thenReturn(1L);

        assertThatThrownBy(() -> setupService.createFirstAdmin("owner", "longenough1"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("already been done");
        verify(userRepository, never()).save(any());
    }

    @Test
    void aShortPasswordIsRefused() {
        when(userRepository.count()).thenReturn(0L);

        assertThatThrownBy(() -> setupService.createFirstAdmin("owner", "short"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("8 characters");
        verify(userRepository, never()).save(any());
    }
}