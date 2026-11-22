package com.vince.pos.identity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @InjectMocks private CustomUserDetailsService service;

    private void givenUserWithRole(String roleName) {
        User user = new User();
        user.setUsername("jane");
        user.setPassword("x");
        user.setRole(roleName);
        when(userRepository.findByUsername("jane")).thenReturn(Optional.of(user));
    }

    private List<String> authoritiesOf(UserDetails details) {
        return details.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
    }

    @Test
    void adminAlwaysGetsEveryPermission() {
        givenUserWithRole("ADMIN");

        List<String> authorities = authoritiesOf(service.loadUserByUsername("jane"));

        assertThat(authorities).contains("ROLE_ADMIN");
        assertThat(authorities).containsAll(
                Arrays.stream(Permission.values()).map(Enum::name).toList());
    }

    @Test
    void otherRolesGetOnlyTheirTickedPermissions() {
        givenUserWithRole("CASHIER");
        Role cashier = new Role();
        cashier.setName("CASHIER");
        cashier.setPermissions(Set.of(Permission.SALE_RETURN));
        when(roleRepository.findById("CASHIER")).thenReturn(Optional.of(cashier));

        List<String> authorities = authoritiesOf(service.loadUserByUsername("jane"));

        assertThat(authorities).containsExactlyInAnyOrder("ROLE_CASHIER", "SALE_RETURN");
    }

    @Test
    void aRoleMissingFromTheTableGetsNoPermissions() {
        givenUserWithRole("GHOST");
        when(roleRepository.findById("GHOST")).thenReturn(Optional.empty());

        assertThat(authoritiesOf(service.loadUserByUsername("jane"))).containsExactly("ROLE_GHOST");
    }
}