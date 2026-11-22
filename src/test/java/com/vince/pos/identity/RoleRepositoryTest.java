package com.vince.pos.identity;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles({"local", "test"})
class RoleRepositoryTest {

    @Autowired private RoleRepository roleRepository;
    @Autowired private TestEntityManager em;

    @Test
    void theDefaultRolesComeFromTheMigration() {
        assertThat(roleRepository.findById("ADMIN")).isPresent();
        assertThat(roleRepository.findById("CASHIER")).isPresent();
    }

    @Test
    void aRoleKeepsItsPermissions() {
        Role role = new Role();
        role.setName("SENIOR_CASHIER");
        role.setDescription("Can take returns and debt payments");
        role.setPermissions(new HashSet<>(Set.of(Permission.SALE_RETURN, Permission.DEBT_PAYMENT)));
        em.persist(role);
        em.flush();
        em.clear();

        Role loaded = roleRepository.findById("SENIOR_CASHIER").orElseThrow();

        assertThat(loaded.getPermissions())
                .containsExactlyInAnyOrder(Permission.SALE_RETURN, Permission.DEBT_PAYMENT);
    }
}