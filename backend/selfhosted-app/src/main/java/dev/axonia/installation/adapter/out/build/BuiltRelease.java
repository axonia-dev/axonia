package dev.axonia.installation.adapter.out.build;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import dev.axonia.installation.application.port.out.RunningReleaseSource;
import dev.axonia.installation.domain.ReleaseVersion;
import dev.axonia.installation.domain.RunningRelease;

/**
 * Reads the release a build baked into {@code META-INF/build-info.properties}; a blank value is no value. The release
 * date is the release's commit time, recorded only beside a version.
 */
@Component
class BuiltRelease implements RunningReleaseSource {

    private final Optional<ReleaseVersion> version;

    private final Optional<String> revision;

    private final Optional<Instant> builtAt;

    private final Clock clock;

    private volatile Instant startedAt;

    BuiltRelease(Optional<BuildProperties> build, Clock clock) {

        this.version = build.flatMap(properties -> present(properties, "release.version"))
                .flatMap(ReleaseVersion::parse);
        this.revision = build.flatMap(properties -> present(properties, "release.revision"));
        this.builtAt = version.isPresent()
                ? build.flatMap(properties -> present(properties, "release.released-at")).map(Instant::parse)
                : Optional.empty();
        this.clock = clock;
        this.startedAt = clock.instant();
    }

    @EventListener(ApplicationReadyEvent.class)
    void started() {

        startedAt = clock.instant();
    }

    @Override
    public RunningRelease current() {

        return new RunningRelease(version, revision, builtAt, startedAt);
    }

    private static Optional<String> present(BuildProperties properties, String key) {

        return Optional.ofNullable(properties.get(key)).map(String::strip).filter(value -> !value.isEmpty());
    }
}
