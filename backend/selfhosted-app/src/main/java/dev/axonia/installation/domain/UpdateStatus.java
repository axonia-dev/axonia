package dev.axonia.installation.domain;

import java.time.Instant;
import java.util.Optional;

/** Whether a release newer than the running one is published, as last learned, or why that is unknown. */
public record UpdateStatus(State state, Optional<Reason> reason, Optional<PublishedRelease> latest, int releasesAhead,
        Optional<Instant> checkedAt) {

    public enum State {
        CURRENT, BEHIND, UNKNOWN
    }

    public enum Reason {
        OFF, UNRELEASED, UNREACHABLE, REFUSED
    }

    public static UpdateStatus unknown(Reason reason) {

        return new UpdateStatus(State.UNKNOWN, Optional.of(reason), Optional.empty(), 0, Optional.empty());
    }
}
