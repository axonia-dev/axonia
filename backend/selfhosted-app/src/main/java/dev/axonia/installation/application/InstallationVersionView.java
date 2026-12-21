package dev.axonia.installation.application;

import java.net.URI;
import java.time.Instant;

import dev.axonia.installation.domain.PublishedRelease;
import dev.axonia.installation.domain.RunningRelease;
import dev.axonia.installation.domain.UpdateStatus;

/** What runs, and whether a newer release is published; every value the installation does not know is null. */
public record InstallationVersionView(Running running, Update update) {

    public record Running(String version, String revision, Instant releasedAt, Instant startedAt) {
    }

    public record Update(UpdateStatus.State state, UpdateStatus.Reason reason, Latest latest, int releasesAhead,
            Instant checkedAt) {
    }

    public record Latest(String version, Instant publishedAt, URI url) {
    }

    static InstallationVersionView of(RunningRelease running, UpdateStatus update) {

        return new InstallationVersionView(
                new Running(running.version().map(Object::toString).orElse(null), running.revision().orElse(null),
                        running.builtAt().orElse(null), running.startedAt()),
                new Update(update.state(), update.reason().orElse(null),
                        update.latest().map(InstallationVersionView::latest).orElse(null), update.releasesAhead(),
                        update.checkedAt().orElse(null)));
    }

    private static Latest latest(PublishedRelease release) {

        return new Latest(release.version().toString(), release.publishedAt(), release.url());
    }
}
