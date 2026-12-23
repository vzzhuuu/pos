package com.vince.pos.settings;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SettingsServiceTest {

    @Mock private SettingsRepository settingsRepository;
    @Mock private AuditService auditService;
    @InjectMocks private SettingsService settingsService;

    private Settings settings(String shopName, String tax) {
        Settings s = new Settings();
        s.setShopName(shopName);
        s.setTaxPercentage(new BigDecimal(tax));
        return s;
    }

    @Test
    void changingTheTaxIsAuditedWithTheOldAndNewValues() {
        when(settingsRepository.findById(1L)).thenReturn(Optional.of(settings("Shop", "10.00")));
        when(settingsRepository.save(any(Settings.class))).thenAnswer(i -> i.getArgument(0));

        settingsService.update(1L, settings("Shop", "12.5"));

        ArgumentCaptor<String> details = ArgumentCaptor.forClass(String.class);
        verify(auditService).record(eq(AuditAction.SETTINGS_CHANGED), any(), any(), any(), details.capture());
        assertThat(details.getValue()).contains("taxPercentage: 10.00 -> 12.5");
    }

    @Test
    void savingTheSameValuesWritesNoAuditEntry() {
        when(settingsRepository.findById(1L)).thenReturn(Optional.of(settings("Shop", "10.00")));
        when(settingsRepository.save(any(Settings.class))).thenAnswer(i -> i.getArgument(0));

        settingsService.update(1L, settings("Shop", "10.0"));   // same rate, written differently

        verify(auditService, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void aTaxOverOneHundredIsRefused() {
        assertThatThrownBy(() -> settingsService.update(1L, settings("Shop", "150")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("between 0 and 100");
        verify(settingsRepository, never()).save(any());
    }

    @Test
    void aNegativeTaxIsRefused() {
        assertThatThrownBy(() -> settingsService.update(1L, settings("Shop", "-1")))
                .isInstanceOf(ValidationException.class);
        verify(settingsRepository, never()).save(any());
    }

    @Test
    void aBlankShopNameIsRefused() {
        assertThatThrownBy(() -> settingsService.update(1L, settings("  ", "10")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Shop name");
        verify(settingsRepository, never()).save(any());
    }

    @Test
    void nearExpiryDaysBelowOneIsRefused() {
        Settings s = settings("Shop", "10");
        s.setNearExpiryDays(0);

        assertThatThrownBy(() -> settingsService.update(1L, s))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Near-expiry days");
        verify(settingsRepository, never()).save(any());
    }

    @Test
    void changingNearExpiryDaysIsAudited() {
        when(settingsRepository.findById(1L)).thenReturn(Optional.of(settings("Shop", "10")));
        when(settingsRepository.save(any(Settings.class))).thenAnswer(i -> i.getArgument(0));
        Settings updated = settings("Shop", "10");
        updated.setNearExpiryDays(120);

        settingsService.update(1L, updated);

        ArgumentCaptor<String> details = ArgumentCaptor.forClass(String.class);
        verify(auditService).record(eq(AuditAction.SETTINGS_CHANGED), any(), any(), any(), details.capture());
        assertThat(details.getValue()).contains("nearExpiryDays: 90 -> 120");
    }

    @Test
    void theNormalSettingsSaveNeverTouchesTheCostingMethods() {
        Settings existing = settings("Shop", "10.00");
        existing.setHppMethod(HppMethod.AVERAGE);
        existing.setRopMethod(RopMethod.MOVING_AVERAGE);
        when(settingsRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(settingsRepository.save(any(Settings.class))).thenAnswer(i -> i.getArgument(0));

        // a browser that knows nothing about the methods: they arrive as the defaults
        Settings saved = settingsService.update(1L, settings("Shop", "12"));

        assertThat(saved.getHppMethod()).isEqualTo(HppMethod.AVERAGE);
        assertThat(saved.getRopMethod()).isEqualTo(RopMethod.MOVING_AVERAGE);
    }
}