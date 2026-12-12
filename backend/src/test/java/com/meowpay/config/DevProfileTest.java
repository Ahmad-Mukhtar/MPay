package com.meowpay.config;

import com.meowpay.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

import static org.assertj.core.api.Assertions.assertThat;

/** Without an explicit profile the app runs as dev, which recreates a dropped database. */
class DevProfileTest extends IntegrationTest {

    @Autowired
    private Environment environment;

    @Test
    void isTheDefaultProfile() {
        assertThat(environment.getActiveProfiles()).isEmpty();
        assertThat(environment.getDefaultProfiles()).containsExactly("dev");
    }

    @Test
    void recreatesADroppedDatabaseOnConnect() {
        assertThat(environment.getProperty("spring.datasource.url")).contains("createDatabaseIfNotExist=true");
    }
}
