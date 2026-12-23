package com.vince.pos.settings;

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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CostingSettingsServiceTest {

    @Mock private SettingsRepository settingsRepository;
    @Mock private AuditService auditService;
    @InjectMocks private CostingSettingsService service;

    private Settings givenSettingsRow() {
        Settings settings = new Settings();   // FIFO and MANUAL, the defaults
        when(settingsRepository.findById(1L)).thenReturn(Optional.of(settings));
        return settings;
    }

    @Test
    void theMethodsAreReadFromTheSettingsRow() {
        Settings settings = new Settings();
        settings.setHppMethod(HppMethod.AVERAGE);
        settings.setRopMethod(RopMethod.MOVING_AVERAGE);
        when(settingsRepository.findAll()).thenReturn(List.of(settings));

        assertThat(service.hppMethod()).isEqualTo(HppMethod.AVERAGE);
        assertThat(service.ropMethod()).isEqualTo(RopMethod.MOVING_AVERAGE);
    }

    @Test
    void withNoSettingsRowThePlainDefaultsApply() {
        when(settingsRepository.findAll()).thenReturn(List.of());

        assertThat(service.hppMethod()).isEqualTo(HppMethod.FIFO);
        assertThat(service.ropMethod()).isEqualTo(RopMethod.MANUAL);
    }

    @Test
    void changingTheHppMethodSavesAndAudits() {
        givenSettingsRow();
        when(settingsRepository.save(any(Settings.class))).thenAnswer(i -> i.getArgument(0));

        Settings saved = service.update(1L, new CostingSettingsRequestDTO(HppMethod.AVERAGE, null));

        assertThat(saved.getHppMethod()).isEqualTo(HppMethod.AVERAGE);
        verify(auditService).record(eq(AuditAction.SETTINGS_CHANGED), eq("Settings"), eq(1L), any(),
                eq("hppMethod: FIFO -> AVERAGE"));
    }

    @Test
    void changingTheRopMethodLeavesTheHppMethodAlone() {
        Settings settings = givenSettingsRow();
        settings.setHppMethod(HppMethod.LIFO);
        when(settingsRepository.save(any(Settings.class))).thenAnswer(i -> i.getArgument(0));

        Settings saved = service.update(1L, new CostingSettingsRequestDTO(null, RopMethod.MOVING_AVERAGE));

        assertThat(saved.getRopMethod()).isEqualTo(RopMethod.MOVING_AVERAGE);
        assertThat(saved.getHppMethod()).isEqualTo(HppMethod.LIFO);
    }

    @Test
    void sendingNothingChangesNothing() {
        givenSettingsRow();

        service.update(1L, new CostingSettingsRequestDTO(null, null));

        verify(settingsRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void sendingTheCurrentMethodsAgainChangesNothing() {
        givenSettingsRow();

        service.update(1L, new CostingSettingsRequestDTO(HppMethod.FIFO, RopMethod.MANUAL));

        verify(settingsRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void unknownSettingsAreRefused() {
        when(settingsRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(9L, new CostingSettingsRequestDTO(HppMethod.LIFO, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Unknown settings");
    }
}