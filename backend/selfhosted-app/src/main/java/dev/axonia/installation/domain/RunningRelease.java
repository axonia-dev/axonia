package dev.axonia.installation.domain;

import java.time.Instant;
import java.util.Optional;

/** The build this process runs: a released version, or none for a build no release made. */
public record RunningRelease(Optional<ReleaseVersion> version, Optional<String> revision, Optional<Instant> builtAt,
        Instant startedAt) {

    public boolean isReleased() {

        return version.isPresent();
    }
}
