package dev.axonia.installation.adapter.out.github;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;

import dev.axonia.installation.application.port.out.ReleaseCatalogException;
import dev.axonia.installation.application.port.out.ReleaseCatalogException.Kind;
import dev.axonia.installation.configuration.GitHubRestClients;
import dev.axonia.installation.domain.PublishedRelease;
import dev.axonia.installation.domain.ReleaseVersion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Against a loopback server, through the client the application builds, pointed at it instead of api.github.com. */
class GitHubReleasesTest {

    private static final String RELEASES = """
            [
              {"tag_name": "v0.9.1", "draft": false, "prerelease": false, "published_at": "2026-12-15T09:00:00Z",
               "html_url": "https://github.com/axonia-dev/axonia/releases/tag/v0.9.1"},
              {"tag_name": "v1.0.0", "draft": true, "prerelease": false, "published_at": null,
               "html_url": "https://github.com/axonia-dev/axonia/releases/tag/untagged-1"},
              {"tag_name": "v1.0.0-rc.1", "draft": false, "prerelease": true, "published_at": "2026-12-18T09:00:00Z",
               "html_url": "https://github.com/axonia-dev/axonia/releases/tag/v1.0.0-rc.1"},
              {"tag_name": "v0.9.2-rc.1", "draft": false, "prerelease": false, "published_at": "2026-12-17T09:00:00Z",
               "html_url": "https://github.com/axonia-dev/axonia/releases/tag/v0.9.2-rc.1"},
              {"tag_name": "latest", "draft": false, "prerelease": false, "published_at": "2026-12-16T09:00:00Z",
               "html_url": "https://github.com/axonia-dev/axonia/releases/tag/latest"},
              {"tag_name": "v0.7.0", "draft": false, "prerelease": false, "published_at": "2026-11-18T10:00:00Z",
               "html_url": "https://github.com/axonia-dev/axonia/releases/tag/v0.7.0"}
            ]
            """;

    private final AtomicReference<Headers> requestHeaders = new AtomicReference<>();

    private final AtomicReference<String> requestUri = new AtomicReference<>();

    private HttpServer server;

    private GitHubReleases releases;

    @BeforeEach
    void startServer() throws IOException {

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        releases = releasesAt("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stopServer() {

        server.stop(0);
    }

    @Test
    void mapsPublishedReleases() throws ReleaseCatalogException {

        // given
        answer(200, RELEASES, Duration.ZERO);

        // when
        var actual = releases.published();

        // then
        assertThat(actual).containsExactly(
                new PublishedRelease(ReleaseVersion.parse("0.9.1").orElseThrow(), Instant.parse("2026-12-15T09:00:00Z"),
                        URI.create("https://github.com/axonia-dev/axonia/releases/tag/v0.9.1")),
                new PublishedRelease(ReleaseVersion.parse("0.7.0").orElseThrow(), Instant.parse("2026-11-18T10:00:00Z"),
                        URI.create("https://github.com/axonia-dev/axonia/releases/tag/v0.7.0")));
        assertThat(requestUri.get()).isEqualTo("/repos/axonia-dev/axonia/releases?per_page=100");
    }

    @Test
    void sendsTheGenericUserAgentAndNoAuthorization() throws ReleaseCatalogException {

        // given
        answer(200, "[]", Duration.ZERO);

        // when
        releases.published();

        // then
        assertThat(requestHeaders.get().get("User-Agent")).containsExactly("axonia-selfhosted");
        assertThat(requestHeaders.get().get("Accept")).containsExactly("application/vnd.github+json");
        assertThat(requestHeaders.get().keySet()).map(name -> name.toLowerCase(Locale.ROOT)).containsOnly("accept",
                "user-agent", "host", "connection", "accept-encoding");
    }

    @Test
    void emptyAnswerIsNoRelease() throws ReleaseCatalogException {

        // given
        answer(200, "", Duration.ZERO);

        // then
        assertThat(releases.published()).isEmpty();
    }

    @Test
    void slowAnswerFailsAsUnreachableWithinTwoSeconds() {

        // given
        answer(200, "[]", Duration.ofSeconds(3));
        var start = Instant.now();

        // then
        assertThatThrownBy(releases::published).isInstanceOf(ReleaseCatalogException.class)
                .extracting(failure -> ((ReleaseCatalogException) failure).kind()).isEqualTo(Kind.UNREACHABLE);
        assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofMillis(2500));
    }

    /** Port 1 is privileged, so nothing a test runs can listen there and the connection is refused at once. */
    @Test
    void refusedConnectionIsUnreachable() {

        // given
        var nobodyListening = releasesAt("http://127.0.0.1:1");

        // then
        assertThatThrownBy(nobodyListening::published).isInstanceOf(ReleaseCatalogException.class)
                .extracting(failure -> ((ReleaseCatalogException) failure).kind()).isEqualTo(Kind.UNREACHABLE);
    }

    @Test
    void rateLimitAnswerIsRefused() {

        // given
        answer(403, "{\"message\": \"API rate limit exceeded\"}", Duration.ZERO);

        // then
        assertThatThrownBy(releases::published).isInstanceOf(ReleaseCatalogException.class)
                .extracting(failure -> ((ReleaseCatalogException) failure).kind()).isEqualTo(Kind.REFUSED);
    }

    @Test
    void serverErrorIsRefused() {

        // given
        answer(502, "Bad gateway", Duration.ZERO);

        // then
        assertThatThrownBy(releases::published).isInstanceOf(ReleaseCatalogException.class)
                .extracting(failure -> ((ReleaseCatalogException) failure).kind()).isEqualTo(Kind.REFUSED);
    }

    @Test
    void malformedAnswerIsRefused() {

        // given
        answer(200, "[{", Duration.ZERO);

        // then
        assertThatThrownBy(releases::published).isInstanceOf(ReleaseCatalogException.class)
                .extracting(failure -> ((ReleaseCatalogException) failure).kind()).isEqualTo(Kind.REFUSED);
    }

    @Test
    void unreadableAnswerIsRefused() {

        // given
        answer(200, "[{\"tag_name\": \"v0.9.1\", \"published_at\": \"yesterday\"}]", Duration.ZERO);

        // then
        assertThatThrownBy(releases::published).isInstanceOf(ReleaseCatalogException.class)
                .extracting(failure -> ((ReleaseCatalogException) failure).kind()).isEqualTo(Kind.REFUSED);
    }

    private static GitHubReleases releasesAt(String baseUrl) {

        return new GitHubReleases(GitHubRestClients.asTheApplicationBuildsIt().mutate().baseUrl(baseUrl).build());
    }

    private void answer(int status, String body, Duration after) {

        server.createContext("/", exchange -> {
            requestHeaders.set(exchange.getRequestHeaders());
            requestUri.set(exchange.getRequestURI().toString());
            try {
                Thread.sleep(after);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            var bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            try (var out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
    }
}
