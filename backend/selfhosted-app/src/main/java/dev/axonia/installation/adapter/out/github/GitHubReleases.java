package dev.axonia.installation.adapter.out.github;

import java.net.URI;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.StreamSupport;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import dev.axonia.installation.application.port.out.ReleaseCatalog;
import dev.axonia.installation.application.port.out.ReleaseCatalogException;
import dev.axonia.installation.application.port.out.ReleaseCatalogException.Kind;
import dev.axonia.installation.domain.PublishedRelease;
import dev.axonia.installation.domain.ReleaseVersion;
import tools.jackson.databind.JsonNode;

/**
 * The releases page of axonia's public repository. Not metered as an integration: an air-gapped installation fails this
 * call by design, and the About dialog already shows that it failed.
 */
@Component
class GitHubReleases implements ReleaseCatalog {

    private final RestClient gitHub;

    GitHubReleases(@Qualifier("gitHubRestClient") RestClient gitHub) {

        this.gitHub = gitHub;
    }

    @Override
    public List<PublishedRelease> published() throws ReleaseCatalogException {

        try {
            var releases = gitHub.get().uri(uri -> uri.pathSegment("repos", "axonia-dev", "axonia", "releases")
                    .queryParam("per_page", 100).build()).retrieve().body(JsonNode.class);
            return releases == null
                    ? List.of()
                    : StreamSupport.stream(releases.spliterator(), false).map(GitHubReleases::published)
                            .flatMap(Optional::stream).toList();
        } catch (ResourceAccessException e) {
            throw new ReleaseCatalogException(Kind.UNREACHABLE, e);
        } catch (RestClientException | DateTimeException | IllegalArgumentException e) {
            throw new ReleaseCatalogException(Kind.REFUSED, e);
        }
    }

    private static Optional<PublishedRelease> published(JsonNode release) {

        if (release.path("draft").asBoolean(false) || release.path("prerelease").asBoolean(false)) {
            return Optional.empty();
        }
        return ReleaseVersion.parse(release.path("tag_name").asString("")).filter(version -> !version.isPreRelease())
                .map(version -> new PublishedRelease(version, Instant.parse(release.path("published_at").asString()),
                        URI.create(release.path("html_url").asString())));
    }
}
