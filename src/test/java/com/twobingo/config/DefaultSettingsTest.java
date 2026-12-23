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
        assertThat(settings.stringPropertyNames().stream().filter(name -> name.startsWith("logging.level."))
                .map(settings::getProperty)).isNotEmpty().doesNotContain("DEBUG", "TRACE");
    }

    @Test
    void devProfile_keepsTheDevelopmentSettings() throws IOException {
        Properties settings = load("application-dev.properties");

        assertThat(settings.getProperty("spring.h2.console.enabled")).isEqualTo("true");
        assertThat(settings.getProperty("logging.level.com.twobingo")).isEqualTo("DEBUG");
    }
}
