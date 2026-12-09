package com.vince.pos.identity;

import com.vince.pos.audit.AuditService;
import com.vince.pos.security.ApprovalDTO;
import com.vince.pos.security.ApprovalService;
import com.vince.pos.shared.exception.ApprovalFailedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InactiveUserApprovalTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CustomUserDetailsService userDetailsService;
    @Mock private AuditService auditService;
    @InjectMocks private ApprovalService approvalService;

    @AfterEach
    void logOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aDeactivatedManagerCannotApproveEvenWithTheRightPin() {
        User manager = new User();
        manager.setUsername("manager");
        manager.setRole("MANAGER");
        manager.setPinHash("PINHASH");
        manager.setActive(false);
        when(userRepository.findByUsername("manager")).thenReturn(Optional.of(manager));

        ApprovalDTO approval = new ApprovalDTO();
        approval.setUsername("manager");
        approval.setPin("1234");

        assertThatThrownBy(() -> approvalService.authorise(Permission.SALE_REVERSE, approval))
                .isInstanceOf(ApprovalFailedException.class);
        verify(passwordEncoder, never()).matches(any(), any());
        verify(auditService, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void aDeactivatedUserIsNotEnabledForLogin() {
        User user = new User();
        user.setUsername("sam");
        user.setActive(false);

        assertThat(new CustomUserDetails(user, Set.of()).isEnabled()).isFalse();
    }

    @Test
    void anActiveUserIsEnabledForLogin() {
        User user = new User();
        user.setUsername("sam");

        assertThat(new CustomUserDetails(user, Set.of()).isEnabled()).isTrue();
    }
}