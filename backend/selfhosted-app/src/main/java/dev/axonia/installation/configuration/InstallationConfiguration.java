package dev.axonia.installation.configuration;

import java.time.Duration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;

import dev.axonia.installation.domain.MailServerOverlay;
import dev.axonia.installation.domain.SettingsKeys;
import io.micrometer.observation.ObservationRegistry;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({InstallationProperties.class, MailServerOverlayProperties.class,
        UpdateCheckProperties.class})
class InstallationConfiguration {

    private static final Duration GITHUB_TIMEOUT = Duration.ofSeconds(1);

    @Bean
    SettingsKeys settingsKeys(InstallationProperties properties) {

        return SettingsKeys.parse(properties.settingsKey(), properties.previousSettingsKeys());
    }

    @Bean
    MailServerOverlay mailServerOverlay(MailServerOverlayProperties properties) {

        return MailServerOverlay.from(properties);
    }

    /**
     * GitHub's API, asked for nothing but public releases: a generic User-Agent, no credentials, no trace context, and
     * one second each to connect and to read, so a member never waits on an unreachable GitHub for long. {@code @Lazy}
     * as {@code CommunicationConfig.chatRestClient} explains: a slice importing this class has no
     * {@code RestClient.Builder}.
     */
    @Bean
    @Lazy
    RestClient gitHubRestClient(RestClient.Builder builder, HttpClientSettings settings,
            ClientHttpRequestFactoryBuilder<?> factories) {

        var bounded = settings.withConnectTimeout(GITHUB_TIMEOUT).withReadTimeout(GITHUB_TIMEOUT);
        return builder.requestFactory(factories.build(bounded)).observationRegistry(ObservationRegistry.NOOP)
                .baseUrl("https://api.github.com").defaultHeader(HttpHeaders.USER_AGENT, "axonia-selfhosted")
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json").build();
    }
}
