package dev.axonia.installation.adapter.in.web;

import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import dev.axonia.installation.application.InstallationVersionView;
import dev.axonia.installation.application.InstallationVersionView.Latest;
import dev.axonia.installation.application.InstallationVersionView.Running;
import dev.axonia.installation.application.InstallationVersionView.Update;
import dev.axonia.installation.domain.UpdateStatus.State;
import dev.axonia.selfhosted.MockOidcIssuer;
import dev.axonia.selfhosted.SelfHostedRequests;
import dev.axonia.selfhosted.SelfHostedSpringBootTest;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;

/** The version through the edge, with real tokens. A test build carries no release, so nothing asks GitHub. */
@SelfHostedSpringBootTest
class InstallationVersionApiTest {

    private static final String PATH = "/axonia/installation/version";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private MockOidcIssuer issuer;

    @Autowired
    private JsonMapper json;

    @Test
    void anyMemberReadsTheVersionOfAnUnreleasedBuild() {

        // given
        var member = issuer.token("member-" + UUID.randomUUID(), Map.of("name", "Bob Member"));

        // when
        var actual = mvc.get().uri(PATH).with(SelfHostedRequests.signedIn(member)).exchange();

        // then
        assertThat(actual).hasStatusOk();
        var body = (ObjectNode) json.readTree(actual.getResponse().getContentAsByteArray());
        var running = (ObjectNode) body.get("running");
        assertThat(Instant.parse(running.remove("startedAt").asString())).isBefore(Instant.now());
        assertThat(body).isEqualTo(json.readTree("""
                {
                  "running": { "version": null, "revision": null, "releasedAt": null },
                  "update": { "state": "UNKNOWN", "reason": "UNRELEASED", "latest": null, "releasesAhead": 0,
                              "checkedAt": null }
                }
                """));
    }

    /** The shape a member's browser reads when a newer release exists, written by the application's own mapper. */
    @Test
    void aReleaseBehindReadsAsTheBrowserExpects() {

        // given
        var view = new InstallationVersionView(
                new Running("0.7.0", "9f2c41a0b1c2", Instant.parse("2026-11-18T10:00:00Z"),
                        Instant.parse("2026-12-19T08:14:00Z")),
                new Update(State.BEHIND, null,
                        new Latest("0.9.1", Instant.parse("2026-12-15T09:00:00Z"),
                                URI.create("https://github.com/axonia-dev/axonia/releases/tag/v0.9.1")),
                        3, Instant.parse("2026-12-21T09:46:00Z")));

        // when
        var actual = json.readTree(json.writeValueAsString(view));

        // then
        assertThat(actual).isEqualTo(json.readTree("""
                {
                  "running": { "version": "0.7.0", "revision": "9f2c41a0b1c2", "releasedAt": "2026-11-18T10:00:00Z",
                               "startedAt": "2026-12-19T08:14:00Z" },
                  "update": { "state": "BEHIND", "reason": null,
                              "latest": { "version": "0.9.1", "publishedAt": "2026-12-15T09:00:00Z",
                                          "url": "https://github.com/axonia-dev/axonia/releases/tag/v0.9.1" },
                              "releasesAhead": 3, "checkedAt": "2026-12-21T09:46:00Z" }
                }
                """));
    }

    @Test
    void anonymousIsRefused() {

        // when
        var actual = mvc.get().uri(PATH).with(SelfHostedRequests.throughTheEdge()).exchange();

        // then
        assertThat(actual).hasStatus(HttpStatus.UNAUTHORIZED);
    }
}
