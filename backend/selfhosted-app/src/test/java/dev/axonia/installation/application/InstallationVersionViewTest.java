package dev.axonia.installation.application;

import java.net.URI;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.axonia.installation.application.InstallationVersionView.Latest;
import dev.axonia.installation.application.InstallationVersionView.Running;
import dev.axonia.installation.application.InstallationVersionView.Update;
import dev.axonia.installation.domain.PublishedRelease;
import dev.axonia.installation.domain.ReleaseVersion;
import dev.axonia.installation.domain.RunningRelease;
import dev.axonia.installation.domain.UpdateStatus;
import dev.axonia.installation.domain.UpdateStatus.Reason;
import dev.axonia.installation.domain.UpdateStatus.State;

import static org.assertj.core.api.Assertions.assertThat;

class InstallationVersionViewTest {

    private static final Instant STARTED = Instant.parse("2026-12-19T08:14:00Z");

    private static final URI RELEASE_PAGE = URI.create("https://github.com/axonia-dev/axonia/releases/tag/v0.9.1");

    @Test
    void of() {

        // given
        var running = new RunningRelease(ReleaseVersion.parse("0.7.0"), Optional.of("9f2c41a0b1c2"),
                Optional.of(Instant.parse("2026-11-18T10:00:00Z")), STARTED);
        var latest = new PublishedRelease(ReleaseVersion.parse("0.9.1").orElseThrow(),
                Instant.parse("2026-12-15T09:00:00Z"), RELEASE_PAGE);
        var status = new UpdateStatus(State.BEHIND, Optional.empty(), Optional.of(latest), 3,
                Optional.of(Instant.parse("2026-12-21T09:46:00Z")));

        // when
        var actual = InstallationVersionView.of(running, status);

        // then
        assertThat(actual).isEqualTo(new InstallationVersionView(
                new Running("0.7.0", "9f2c41a0b1c2", Instant.parse("2026-11-18T10:00:00Z"), STARTED),
                new Update(State.BEHIND, null, new Latest("0.9.1", Instant.parse("2026-12-15T09:00:00Z"), RELEASE_PAGE),
                        3, Instant.parse("2026-12-21T09:46:00Z"))));
    }

    @Test
    void of_unreleased() {

        // given
        var running = new RunningRelease(Optional.empty(), Optional.empty(), Optional.empty(), STARTED);

        // when
        var actual = InstallationVersionView.of(running, UpdateStatus.unknown(Reason.UNRELEASED));

        // then
        assertThat(actual).isEqualTo(new InstallationVersionView(new Running(null, null, null, STARTED),
                new Update(State.UNKNOWN, Reason.UNRELEASED, null, 0, null)));
    }
}
