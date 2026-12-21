package dev.axonia.installation.configuration;

import java.util.concurrent.atomic.AtomicReference;

import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.http.client.autoconfigure.HttpClientAutoConfiguration;
import org.springframework.boot.http.client.autoconfigure.imperative.ImperativeHttpClientAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.RestClient;

import dev.axonia.installation.domain.TestKeys;

/** The GitHub client as the application builds it: the auto-configured builder, settings and request factory. */
public final class GitHubRestClients {

    private GitHubRestClients() {
    }

    public static RestClient asTheApplicationBuildsIt() {

        var client = new AtomicReference<RestClient>();
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(HttpClientAutoConfiguration.class,
                        ImperativeHttpClientAutoConfiguration.class, RestClientAutoConfiguration.class))
                .withUserConfiguration(InstallationConfiguration.class)
                .withPropertyValues("axonia.installation.settings-key=" + TestKeys.CURRENT)
                .run(context -> client.set(context.getBean("gitHubRestClient", RestClient.class)));
        return client.get();
    }
}
