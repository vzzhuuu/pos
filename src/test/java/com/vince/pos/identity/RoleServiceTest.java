package com.vince.pos.identity;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RoleServiceTest {

    @Mock private RoleRepository roleRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuditService auditService;
    @InjectMocks private RoleService roleService;

    private RoleRequestDTO request(String name, Permission... permissions) {
        RoleRequestDTO dto = new RoleRequestDTO();
        dto.setName(name);
        dto.setPermissions(Set.of(permissions));
        return dto;
    }

    @Test
    void roleNamesAreTidiedToUpperCaseWithUnderscores() {
        when(roleRepository.save(any(Role.class))).thenAnswer(i -> i.getArgument(0));

        Role created = roleService.create(request("  senior cashier ", Permission.SALE_RETURN));

        assertThat(created.getName()).isEqualTo("SENIOR_CASHIER");
        assertThat(created.getPermissions()).containsExactly(Permission.SALE_RETURN);
        verify(auditService).record(eq(AuditAction.ROLE_CHANGED), any(), any(), any(), any());
    }

    @Test
    void aBadNameIsRefused() {
        assertThatThrownBy(() -> roleService.create(request("1 !!")))
                .isInstanceOf(ValidationException.class);
        verify(roleRepository, never()).save(any());
    }

    @Test
    void creatingARoleThatExistsIsRefused() {
        when(roleRepository.existsById("CASHIER")).thenReturn(true);

        assertThatThrownBy(() -> roleService.create(request("cashier")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    void updatingReplacesThePermissionsAndIsAudited() {
        Role cashier = new Role();
        cashier.setName("CASHIER");
        cashier.setPermissions(new HashSet<>(Set.of(Permission.SALE_RETURN)));
        when(roleRepository.findById("CASHIER")).thenReturn(Optional.of(cashier));
        when(roleRepository.save(any(Role.class))).thenAnswer(i -> i.getArgument(0));

        Role updated = roleService.update("CASHIER", request("CASHIER", Permission.DEBT_PAYMENT));

        assertThat(updated.getPermissions()).containsExactly(Permission.DEBT_PAYMENT);
        verify(auditService).record(eq(AuditAction.ROLE_CHANGED), any(), any(), any(), any());
    }

    @Test
    void theAdminRoleCanNeitherBeEditedNorDeleted() {
        assertThatThrownBy(() -> roleService.update("ADMIN", request("ADMIN")))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> roleService.delete("ADMIN"))
                .isInstanceOf(ValidationException.class);
        verify(roleRepository, never()).save(any());
        verify(roleRepository, never()).delete(any());
    }

    @Test
    void aRoleStillAssignedToUsersCannotBeDeleted() {
        when(roleRepository.findById("CASHIER")).thenReturn(Optional.of(new Role()));
        when(userRepository.existsByRole("CASHIER")).thenReturn(true);

        assertThatThrownBy(() -> roleService.delete("CASHIER"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("still have this role");
        verify(roleRepository, never()).delete(any());
    }
}