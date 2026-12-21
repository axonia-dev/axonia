package dev.axonia.installation.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;

import dev.axonia.installation.application.UpdateCheckSettings;

@ConfigurationProperties("axonia.installation.update-check")
record UpdateCheckProperties(boolean enabled) implements UpdateCheckSettings {
}
