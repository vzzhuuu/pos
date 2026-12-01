package com.vince.pos;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class DefaultProfileIsSafeTest {

    @Test
    void theDefaultProfilesNeverTurnOnSeedDataOrDemoData() throws Exception {
        Properties properties = new Properties();
        try (InputStream in = new ClassPathResource("application.properties").getInputStream()) {
            properties.load(in);
        }
        String active = properties.getProperty("spring.profiles.active", "");
        assertThat(active.split(",")).doesNotContain("dev", "demo");
    }
}