package com.vince.pos.identity;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.security.ApprovalDTO;
import com.vince.pos.security.ApprovalService;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ApprovalServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CustomUserDetailsService userDetailsService;
    @Mock private AuditService auditService;
    @InjectMocks private ApprovalService service;

    @AfterEach
    void logOut() {
        SecurityContextHolder.clearContext();
    }

    private void loggedInWith(String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "jane", "x", AuthorityUtils.createAuthorityList(authorities)));
    }

    private ApprovalDTO approval(String username, String pin) {
        ApprovalDTO dto = new ApprovalDTO();
        dto.setUsername(username);
        dto.setPin(pin);
        return dto;
    }

    private User approver(int failedAttempts, LocalDateTime lockedUntil) {
        User sam = new User();
        sam.setUsername("sam");
        sam.setRole("MANAGER");
        sam.setPinHash("PINHASH");
        sam.setPinFailedAttempts(failedAttempts);
        sam.setPinLockedUntil(lockedUntil);
        return sam;
    }

    @Test
    void aUserWhoHasThePermissionNeedsNoApproval() {
        loggedInWith("SALE_RETURN");

        assertThatCode(() -> service.authorise(Permission.SALE_RETURN, null)).doesNotThrowAnyException();
        verifyNoInteractions(userRepository);
    }

    @Test
    void withoutThePermissionOrAnApprovalTheActionIsRefused() {
        loggedInWith("ROLE_CASHIER");

        assertThatThrownBy(() -> service.authorise(Permission.SALE_RETURN, null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void anUnknownApproverGetsTheGenericFailure() {
        loggedInWith("ROLE_CASHIER");
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.authorise(Permission.SALE_RETURN, approval("ghost", "1234")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Approval failed");
    }

    @Test
    void aWrongPinIsRefusedAndCounted() {
        loggedInWith("ROLE_CASHIER");
        User sam = approver(0, null);
        when(userRepository.findByUsername("sam")).thenReturn(Optional.of(sam));
        when(passwordEncoder.matches("0000", "PINHASH")).thenReturn(false);

        assertThatThrownBy(() -> service.authorise(Permission.SALE_RETURN, approval("sam", "0000")))
                .isInstanceOf(ValidationException.class);

        assertThat(sam.getPinFailedAttempts()).isEqualTo(1);
        verify(userRepository).save(sam);
    }

    @Test
    void theFifthWrongPinLocksTheApprover() {
        loggedInWith("ROLE_CASHIER");
        User sam = approver(4, null);
        when(userRepository.findByUsername("sam")).thenReturn(Optional.of(sam));
        when(passwordEncoder.matches("0000", "PINHASH")).thenReturn(false);

        assertThatThrownBy(() -> service.authorise(Permission.SALE_RETURN, approval("sam", "0000")))
                .isInstanceOf(ValidationException.class);

        assertThat(sam.getPinLockedUntil()).isAfter(LocalDateTime.now());
        assertThat(sam.getPinFailedAttempts()).isZero();
        verify(auditService).record(eq(AuditAction.APPROVAL_LOCKED), any(), any(), any(), any());
    }

    @Test
    void aLockedApproverIsRefusedEvenWithTheRightPin() {
        loggedInWith("ROLE_CASHIER");
        User sam = approver(0, LocalDateTime.now().plusHours(1));
        when(userRepository.findByUsername("sam")).thenReturn(Optional.of(sam));

        assertThatThrownBy(() -> service.authorise(Permission.SALE_RETURN, approval("sam", "1234")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Too many wrong PINs");
        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    void anApproverWhoLacksThePermissionIsRefusedAndNothingIsApproved() {
        loggedInWith("ROLE_CASHIER");
        User sam = approver(0, null);
        when(userRepository.findByUsername("sam")).thenReturn(Optional.of(sam));
        when(passwordEncoder.matches("1234", "PINHASH")).thenReturn(true);
        when(userDetailsService.permissionsOf("MANAGER")).thenReturn(Set.of(Permission.DEBT_PAYMENT));

        assertThatThrownBy(() -> service.authorise(Permission.SALE_RETURN, approval("sam", "1234")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("not allowed");
        verify(auditService, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void aGoodApprovalClearsTheCounterAndIsAudited() {
        loggedInWith("ROLE_CASHIER");
        User sam = approver(3, null);
        when(userRepository.findByUsername("sam")).thenReturn(Optional.of(sam));
        when(passwordEncoder.matches("1234", "PINHASH")).thenReturn(true);
        when(userDetailsService.permissionsOf("MANAGER")).thenReturn(Set.of(Permission.SALE_RETURN));

        assertThatCode(() -> service.authorise(Permission.SALE_RETURN, approval("sam", "1234")))
                .doesNotThrowAnyException();

        assertThat(sam.getPinFailedAttempts()).isZero();
        verify(auditService).record(eq(AuditAction.APPROVAL_GRANTED), any(), any(), any(), any());
    }

    @Test
    void settingAPinNeedsTheCorrectPassword() {
        User jane = new User();
        jane.setPassword("PWHASH");
        when(userRepository.findByUsername("jane")).thenReturn(Optional.of(jane));
        when(passwordEncoder.matches("wrong", "PWHASH")).thenReturn(false);

        assertThatThrownBy(() -> service.setPin("jane", "wrong", "1234"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("password");
        verify(userRepository, never()).save(any());
    }

    @Test
    void aPinMustBeFourToSixDigits() {
        User jane = new User();
        jane.setPassword("PWHASH");
        when(userRepository.findByUsername("jane")).thenReturn(Optional.of(jane));
        when(passwordEncoder.matches("pw", "PWHASH")).thenReturn(true);

        assertThatThrownBy(() -> service.setPin("jane", "pw", "12ab"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("4 to 6 digits");
        verify(userRepository, never()).save(any());
    }

    @Test
    void aGoodPinIsStoredHashedAndClearsAnyLock() {
        User jane = new User();
        jane.setPassword("PWHASH");
        jane.setPinFailedAttempts(3);
        jane.setPinLockedUntil(LocalDateTime.now().plusMinutes(2));
        when(userRepository.findByUsername("jane")).thenReturn(Optional.of(jane));
        when(passwordEncoder.matches("pw", "PWHASH")).thenReturn(true);
        when(passwordEncoder.encode("123456")).thenReturn("PINHASH");

        service.setPin("jane", "pw", "123456");

        assertThat(jane.getPinHash()).isEqualTo("PINHASH");
        assertThat(jane.getPinFailedAttempts()).isZero();
        assertThat(jane.getPinLockedUntil()).isNull();
        verify(userRepository).save(jane);
    }
}