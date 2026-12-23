package com.vince.pos.settings;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles({"local", "test"})
class SettingsMigrationTest {

    @Autowired private SettingsRepository settingsRepository;

    @Test
    void aFreshDatabaseStartsWithExactlyOneSettingsRowThatIsUsable() {
        assertThat(settingsRepository.findAll()).hasSize(1);
        Settings settings = settingsRepository.findAll().get(0);
        assertThat(settings.getShopName()).isNotBlank();
        assertThat(settings.getTaxPercentage()).isNotNull();
    }

    @Test
    void aFreshDatabaseStartsWithTheFifoAndManualDefaults() {
        Settings settings = settingsRepository.findAll().get(0);
        assertThat(settings.getHppMethod()).isEqualTo(HppMethod.FIFO);
        assertThat(settings.getRopMethod()).isEqualTo(RopMethod.MANUAL);
    }
}