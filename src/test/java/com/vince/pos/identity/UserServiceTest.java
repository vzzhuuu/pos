package com.vince.pos.identity;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private RoleRepository roleRepository;
    @Mock private AuditService auditService;
    @InjectMocks private UserService userService;

    @AfterEach
    void logOut() {
        SecurityContextHolder.clearContext();
    }

    private User newUser(String username, String password, String role) {
        User user = new User();
        user.setUsername(username);
        user.setPassword(password);
        user.setRole(role);
        return user;
    }

    @Test
    void aUserCannotBeCreatedWithARoleThatDoesNotExist() {
        User user = newUser("jane", "longenough1", "NOPE");
        when(roleRepository.existsById("NOPE")).thenReturn(false);

        assertThatThrownBy(() -> userService.create(user))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("role");
    }

    @Test
    void updatingWithoutAPasswordKeepsTheCurrentOne() {
        User existing = newUser("jane", "OLDHASH", "CASHIER");
        when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(roleRepository.existsById("CASHIER")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        User edit = newUser("jane", null, "CASHIER");   // no password sent

        User result = userService.update(1L, edit);

        assertThat(result.getPassword()).isEqualTo("OLDHASH");
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void updatingToAnUnknownRoleIsRefused() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(new User()));
        when(roleRepository.existsById("NOPE")).thenReturn(false);

        assertThatThrownBy(() -> userService.update(1L, newUser("jane", null, "NOPE")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("role");
    }

    @Test
    void aShortPasswordIsRefusedWhenCreatingAUser() {
        assertThatThrownBy(() -> userService.create(newUser("jane", "short", "CASHIER")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("8 characters");
        verify(userRepository, never()).save(any());
    }

    @Test
    void aShortNewPasswordIsRefusedWhenEditingAUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(newUser("jane", "OLDHASH", "CASHIER")));
        when(roleRepository.existsById("CASHIER")).thenReturn(true);

        assertThatThrownBy(() -> userService.update(1L, newUser("jane", "short", "CASHIER")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("8 characters");
        verify(userRepository, never()).save(any());
    }

    @Test
    void creatingAUserIsAudited() {
        when(roleRepository.existsById("CASHIER")).thenReturn(true);
        when(passwordEncoder.encode("longenough1")).thenReturn("HASH");
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        userService.create(newUser("jane", "longenough1", "CASHIER"));

        verify(auditService).record(eq(AuditAction.USER_CREATED), any(), any(), any(), any());
    }

    @Test
    void aUsernameThatIsAlreadyTakenIsRefused() {
        User other = newUser("jane", "HASH", "CASHIER");
        other.setId(5L);
        when(roleRepository.existsById("CASHIER")).thenReturn(true);
        when(userRepository.findByUsername("jane")).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> userService.create(newUser("jane", "longenough1", "CASHIER")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("already taken");
        verify(userRepository, never()).save(any());
    }

    @Test
    void updatingAUserIsAuditedAndTheAuditNeverContainsAPassword() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(newUser("jane", "OLDHASH", "CASHIER")));
        when(roleRepository.existsById("SENIOR_CASHIER")).thenReturn(true);
        when(passwordEncoder.encode("newpassword1")).thenReturn("NEWHASH");
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        userService.update(1L, newUser("jane", "newpassword1", "SENIOR_CASHIER"));

        ArgumentCaptor<String> details = ArgumentCaptor.forClass(String.class);
        verify(auditService).record(eq(AuditAction.USER_UPDATED), any(), any(), any(), details.capture());
        assertThat(details.getValue())
                .contains("role: CASHIER -> SENIOR_CASHIER")
                .contains("password changed")
                .doesNotContain("newpassword1")
                .doesNotContain("NEWHASH");
    }

    @Test
    void theLastAdminCannotBeDemoted() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(newUser("owner", "HASH", "ADMIN")));
        when(roleRepository.existsById("CASHIER")).thenReturn(true);
        when(userRepository.countByRoleAndActive("ADMIN", true)).thenReturn(1L);

        assertThatThrownBy(() -> userService.update(1L, newUser("owner", null, "CASHIER")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("at least one admin");
        verify(userRepository, never()).save(any());
    }

    @Test
    void theLastAdminCannotBeDeleted() {
        User owner = newUser("owner", "HASH", "ADMIN");
        when(userRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(userRepository.countByRoleAndActive("ADMIN", true)).thenReturn(1L);

        assertThatThrownBy(() -> userService.delete(1L))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("at least one admin");
        verify(userRepository, never()).delete(any());
    }

    @Test
    void aUserCannotDeleteTheirOwnAccount() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("jane", "x", AuthorityUtils.NO_AUTHORITIES));
        when(userRepository.findById(1L)).thenReturn(Optional.of(newUser("jane", "HASH", "CASHIER")));

        assertThatThrownBy(() -> userService.delete(1L))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("your own account");
        verify(userRepository, never()).delete(any());
    }

    @Test
    void aUserWithRecordedSalesCannotBeDeletedAndNothingIsAudited() {
        User sam = newUser("sam", "HASH", "CASHIER");
        when(userRepository.findById(1L)).thenReturn(Optional.of(sam));
        doThrow(new DataIntegrityViolationException("foreign key")).when(userRepository).delete(sam);

        assertThatThrownBy(() -> userService.delete(1L))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("cannot be deleted");
        verify(auditService, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void deletingAUserIsAudited() {
        User sam = newUser("sam", "HASH", "CASHIER");
        when(userRepository.findById(1L)).thenReturn(Optional.of(sam));

        userService.delete(1L);

        verify(userRepository).delete(sam);
        verify(auditService).record(eq(AuditAction.USER_DELETED), any(), any(), any(), any());
    }

    @Test
    void aUserCanBeDeactivatedAndItIsAudited() {
        User sam = newUser("sam", "HASH", "CASHIER");
        when(userRepository.findById(1L)).thenReturn(Optional.of(sam));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        User result = userService.setActive(1L, false);

        assertThat(result.isActive()).isFalse();
        verify(auditService).record(eq(AuditAction.USER_DEACTIVATED), any(), any(), any(), any());
    }

    @Test
    void aDeactivatedUserCanBeReactivatedAndItIsAudited() {
        User sam = newUser("sam", "HASH", "CASHIER");
        sam.setActive(false);
        when(userRepository.findById(1L)).thenReturn(Optional.of(sam));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        User result = userService.setActive(1L, true);

        assertThat(result.isActive()).isTrue();
        verify(auditService).record(eq(AuditAction.USER_REACTIVATED), any(), any(), any(), any());
    }

    @Test
    void deactivatingSomeoneAlreadyDeactivatedChangesAndAuditsNothing() {
        User sam = newUser("sam", "HASH", "CASHIER");
        sam.setActive(false);
        when(userRepository.findById(1L)).thenReturn(Optional.of(sam));

        userService.setActive(1L, false);

        verify(userRepository, never()).save(any());
        verify(auditService, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void aUserCannotDeactivateTheirOwnAccount() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("jane", "x", AuthorityUtils.NO_AUTHORITIES));
        when(userRepository.findById(1L)).thenReturn(Optional.of(newUser("jane", "HASH", "CASHIER")));

        assertThatThrownBy(() -> userService.setActive(1L, false))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("your own account");
        verify(userRepository, never()).save(any());
    }

    @Test
    void theLastActiveAdminCannotBeDeactivated() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(newUser("owner", "HASH", "ADMIN")));
        when(userRepository.countByRoleAndActive("ADMIN", true)).thenReturn(1L);

        assertThatThrownBy(() -> userService.setActive(1L, false))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("at least one admin");
        verify(userRepository, never()).save(any());
    }

    @Test
    void anAdminCanBeDeactivatedWhileAnotherActiveAdminRemains() {
        User second = newUser("second", "HASH", "ADMIN");
        when(userRepository.findById(2L)).thenReturn(Optional.of(second));
        when(userRepository.countByRoleAndActive("ADMIN", true)).thenReturn(2L);
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        assertThat(userService.setActive(2L, false).isActive()).isFalse();
    }

    @Test
    void aDeactivatedAdminDoesNotCountAndCanBeDemotedFreely() {
        User old = newUser("old-admin", "HASH", "ADMIN");
        old.setActive(false);
        when(userRepository.findById(1L)).thenReturn(Optional.of(old));
        when(roleRepository.existsById("CASHIER")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        assertThat(userService.update(1L, newUser("old-admin", null, "CASHIER")).getRole()).isEqualTo("CASHIER");
    }

    @Test
    void creatingAUserAlwaysStartsThemActiveWhateverTheRequestSays() {
        when(roleRepository.existsById("CASHIER")).thenReturn(true);
        when(passwordEncoder.encode("longenough1")).thenReturn("HASH");
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));
        User request = newUser("jane", "longenough1", "CASHIER");
        request.setActive(false);
        request.setId(42L);

        User saved = userService.create(request);

        assertThat(saved.isActive()).isTrue();
        assertThat(saved.getId()).isNull();
    }

    @Test
    void editingAUserNeverChangesWhetherTheyAreActive() {
        User existing = newUser("jane", "OLDHASH", "CASHIER");
        when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(roleRepository.existsById("CASHIER")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));
        User edit = newUser("jane", null, "CASHIER");
        edit.setActive(false);

        assertThat(userService.update(1L, edit).isActive()).isTrue();
    }
}