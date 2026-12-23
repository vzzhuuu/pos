package com.vince.pos.pharmacy;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CompositionServiceTest {

    @Mock private CompositionRepository compositionRepository;
    @Mock private AuditService auditService;
    @InjectMocks private CompositionService service;

    // The database gives a new composition id 4 the first time it is saved
    private void givenSavingAssignsAnId() {
        when(compositionRepository.save(any(Composition.class))).thenAnswer(i -> {
            Composition composition = i.getArgument(0);
            if (composition.getId() == null) composition.setId(4L);
            return composition;
        });
    }

    private Composition givenAnExisting(Long id, String name, boolean active) {
        Composition composition = new Composition(id, name, active);
        when(compositionRepository.findById(id)).thenReturn(Optional.of(composition));
        return composition;
    }

    @Test
    void aNewCompositionHasItsNameTidiedAndIsAudited() {
        givenSavingAssignsAnId();

        Composition saved = service.create(new CompositionRequestDTO("  Amoxicillin   trihydrate ", null));

        assertThat(saved.getName()).isEqualTo("Amoxicillin trihydrate");
        assertThat(saved.isActive()).isTrue();
        verify(auditService).record(eq(AuditAction.COMPOSITION_CREATED), eq("Composition"), eq(4L),
                isNull(), eq("Amoxicillin trihydrate"));
    }

    @Test
    void aBlankNameIsRefused() {
        assertThatThrownBy(() -> service.create(new CompositionRequestDTO("   ", null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("cannot be empty");
    }

    @Test
    void aVeryLongNameIsRefused() {
        assertThatThrownBy(() -> service.create(new CompositionRequestDTO("x".repeat(256), null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("too long");
    }

    @Test
    void aNameThatAlreadyExistsIsRefusedWhateverItsCase() {
        when(compositionRepository.findByNameIgnoreCase("caffeine"))
                .thenReturn(Optional.of(new Composition(1L, "Caffeine", true)));

        assertThatThrownBy(() -> service.create(new CompositionRequestDTO("caffeine", null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("already exists");

        verify(compositionRepository, never()).save(any());
    }

    @Test
    void renamingACompositionIsAudited() {
        givenAnExisting(2L, "Caffine", true);
        givenSavingAssignsAnId();

        Composition saved = service.update(2L, new CompositionRequestDTO("Caffeine", null));

        assertThat(saved.getName()).isEqualTo("Caffeine");
        verify(auditService).record(eq(AuditAction.COMPOSITION_UPDATED), eq("Composition"), eq(2L),
                isNull(), contains("name: Caffine -> Caffeine"));
    }

    @Test
    void aCompositionMayChangeTheCaseOfItsOwnName() {
        givenAnExisting(2L, "amoxicillin", true);
        when(compositionRepository.findByNameIgnoreCase("Amoxicillin"))
                .thenReturn(Optional.of(new Composition(2L, "amoxicillin", true)));
        givenSavingAssignsAnId();

        Composition saved = service.update(2L, new CompositionRequestDTO("Amoxicillin", null));

        assertThat(saved.getName()).isEqualTo("Amoxicillin");
    }

    @Test
    void renamingToSomeoneElsesNameIsRefused() {
        givenAnExisting(2L, "Caffeine", true);
        when(compositionRepository.findByNameIgnoreCase("Paracetamol"))
                .thenReturn(Optional.of(new Composition(3L, "Paracetamol", true)));

        assertThatThrownBy(() -> service.update(2L, new CompositionRequestDTO("Paracetamol", null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("already exists");

        verify(compositionRepository, never()).save(any());
    }

    @Test
    void switchingACompositionOffKeepsItsNameAndIsAudited() {
        Composition existing = givenAnExisting(2L, "Caffeine", true);
        givenSavingAssignsAnId();

        service.update(2L, new CompositionRequestDTO(null, false));

        assertThat(existing.getName()).isEqualTo("Caffeine");
        assertThat(existing.isActive()).isFalse();
        verify(auditService).record(eq(AuditAction.COMPOSITION_UPDATED), eq("Composition"), eq(2L),
                isNull(), contains("active: true -> false"));
    }

    @Test
    void anUpdateThatChangesNothingSavesAndAuditsNothing() {
        givenAnExisting(2L, "Caffeine", true);

        service.update(2L, new CompositionRequestDTO("Caffeine", true));

        verify(compositionRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void anUnknownCompositionIsRefused() {
        when(compositionRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(9L, new CompositionRequestDTO("Caffeine", null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Unknown composition");
    }

    @Test
    void theActiveOnlyListLeavesOutSwitchedOffOnes() {
        List<Composition> active = List.of(new Composition(1L, "Caffeine", true));
        when(compositionRepository.findByActiveTrueOrderByNameAsc()).thenReturn(active);

        assertThat(service.list(true)).isEqualTo(active);
    }

    @Test
    void theFullListIncludesSwitchedOffOnes() {
        List<Composition> all = List.of(new Composition(1L, "Caffeine", true),
                new Composition(2L, "Old stuff", false));
        when(compositionRepository.findAllByOrderByNameAsc()).thenReturn(all);

        assertThat(service.list(false)).isEqualTo(all);
    }
}