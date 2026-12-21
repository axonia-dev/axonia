package dev.axonia.installation.adapter.out.build;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.springframework.boot.info.BuildProperties;

import dev.axonia.SteppableClock;
import dev.axonia.installation.domain.ReleaseVersion;

import static org.assertj.core.api.Assertions.assertThat;

class BuiltReleaseTest {

    private static final Instant BUILT = Instant.parse("2026-11-18T10:00:00Z");

    private static final Instant REPRODUCIBLE_PIN = Instant.parse("1980-02-01T00:00:00Z");

    private final SteppableClock clock = new SteppableClock(Instant.parse("2026-12-19T08:14:00Z"));

    @Test
    void blankVersionIsUnreleased() {

        // given
        var source = new BuiltRelease(Optional.of(build("", "")), clock);

        // when
        var actual = source.current();

        // then
        assertThat(actual.isReleased()).isFalse();
        assertThat(actual.version()).isEmpty();
        assertThat(actual.revision()).isEmpty();
        assertThat(actual.builtAt()).isEmpty();
    }

    @Test
    void unreleasedBuildKeepsItsRevision() {

        // given
        var source = new BuiltRelease(Optional.of(build(" ", "9f2c41a")), clock);

        // when
        var actual = source.current();

        // then
        assertThat(actual.isReleased()).isFalse();
        assertThat(actual.revision()).contains("9f2c41a");
        assertThat(actual.builtAt()).isEmpty();
    }

    @Test
    void noBuildPropertiesIsUnreleased() {

        // given
        var source = new BuiltRelease(Optional.empty(), clock);

        // when
        var actual = source.current();

        // then
        assertThat(actual.isReleased()).isFalse();
        assertThat(actual.revision()).isEmpty();
        assertThat(actual.builtAt()).isEmpty();
    }

    @Test
    void releasedBuildCarriesVersionRevisionAndTime() {

        // given
        var revision = "9f2c41a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d5e6";
        var source = new BuiltRelease(Optional.of(build("0.7.0", revision)), clock);

        // when
        var actual = source.current();

        // then
        assertThat(actual.isReleased()).isTrue();
        assertThat(actual.version()).contains(new ReleaseVersion(0, 7, 0, ""));
        assertThat(actual.revision()).contains(revision);
        assertThat(actual.builtAt()).contains(BUILT);
    }

    @Test
    void versionWithoutReleaseTimeHasNoReleaseDate() {

        // given
        var source = new BuiltRelease(Optional.of(withoutReleaseTime("0.7.0")), clock);

        // when
        var actual = source.current();

        // then
        assertThat(actual.isReleased()).isTrue();
        assertThat(actual.builtAt()).isEmpty();
    }

    @Test
    void startedAtComesFromTheClock() {

        // given
        var source = new BuiltRelease(Optional.empty(), clock);
        clock.advance(Duration.ofSeconds(42));
        var ready = clock.instant();

        // when
        source.started();
        clock.advance(Duration.ofHours(1));

        // then
        assertThat(source.current().startedAt()).isEqualTo(ready);
    }

    private static BuildProperties build(String version, String revision) {

        var entries = new Properties();
        entries.setProperty("time", BUILT.toString());
        entries.setProperty("release.version", version);
        entries.setProperty("release.revision", revision);
        entries.setProperty("release.released-at", BUILT.toString());
        return new BuildProperties(entries);
    }

    private static BuildProperties withoutReleaseTime(String version) {

        var entries = new Properties();
        entries.setProperty("time", REPRODUCIBLE_PIN.toString());
        entries.setProperty("release.version", version);
        return new BuildProperties(entries);
    }
}
