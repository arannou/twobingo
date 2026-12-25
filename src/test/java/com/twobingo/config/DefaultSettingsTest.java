package com.twobingo.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import java.io.IOException;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

/** TB-25: without a profile, the application must not start with the development settings. */
class DefaultSettingsTest {

    private static Properties load(String file) throws IOException {
        return PropertiesLoaderUtils.loadProperties(new ClassPathResource(file));
    }

    @Test
    void defaultSettings_areSafe() throws IOException {
        Properties settings = load("application.properties");

        assertThat(settings.getProperty("spring.h2.console.enabled", "false")).isEqualTo("false");
        assertThat(settings.getProperty("spring.mvc.log-request-details", "false")).isEqualTo("false");
        assertThat(settings.getProperty("server.error.include-stacktrace")).isEqualTo("never");
        assertThat(settings.getProperty("spring.profiles.active")).isNull();
        // TB-16: no admin account without the variables
        assertThat(settings.getProperty("twobingo.admin.username")).isEqualTo("${TWOBINGO_ADMIN_USERNAME:}");
        assertThat(settings.getProperty("twobingo.admin.password")).isEqualTo("${TWOBINGO_ADMIN_PASSWORD:}");
        assertThat(settings.stringPropertyNames().stream().filter(name -> name.startsWith("logging.level."))
                .map(settings::getProperty)).isNotEmpty().doesNotContain("DEBUG", "TRACE");
    }

    /** TB-26: a ping of the pool, or an unused connection, would keep the database awake and use its free hours. */
    @Test
    void cloudRunProfile_letsTheDatabaseSleep() throws IOException {
        Properties settings = load("application-cloudrun.properties");

        assertThat(settings.getProperty("spring.datasource.hikari.keepalive-time")).isEqualTo("0");
        assertThat(settings.getProperty("spring.datasource.hikari.minimum-idle")).isEqualTo("0");
        assertThat(settings.getProperty("server.tomcat.remoteip.internal-proxies")).isEqualTo("127\\.0\\.0\\.1");
    }

    @Test
    void devProfile_keepsTheDevelopmentSettings() throws IOException {
        Properties settings = load("application-dev.properties");

        assertThat(settings.getProperty("spring.h2.console.enabled")).isEqualTo("true");
        assertThat(settings.getProperty("logging.level.com.twobingo")).isEqualTo("DEBUG");
    }
}
