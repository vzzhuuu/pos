package com.vince.pos.pharmacy;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles({"local", "test"})
class CompositionTableTest {

    @Autowired private CompositionRepository compositionRepository;
    @Autowired private EntityManager entityManager;

    @Test
    void aSavedCompositionComesBackAsItWas() {
        Composition saved = compositionRepository.saveAndFlush(new Composition(null, "Caffeine", false));
        entityManager.clear();

        Composition reloaded = compositionRepository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getName()).isEqualTo("Caffeine");
        assertThat(reloaded.isActive()).isFalse();
    }

    @Test
    void twoNamesThatDifferOnlyByCaseCannotBothExist() {
        compositionRepository.saveAndFlush(new Composition(null, "Paracetamol", true));

        assertThatThrownBy(() -> compositionRepository.saveAndFlush(new Composition(null, "PARACETAMOL", true)))
                .hasRootCauseInstanceOf(java.sql.SQLException.class);
    }
}