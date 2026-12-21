package dev.axonia.installation.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReleaseVersionTest {

    @Test
    void parsesWithAndWithoutPrefix() {

        // when
        var actual = ReleaseVersion.parse("v0.7.0");

        // then
        assertThat(actual).isEqualTo(ReleaseVersion.parse("0.7.0")).contains(new ReleaseVersion(0, 7, 0, ""));
        assertThat(actual.orElseThrow()).hasToString("0.7.0");
        assertThat(actual.orElseThrow().isPreRelease()).isFalse();
    }

    @Test
    void ordersNumericallyNotLexically() {

        // given
        var later = version("0.10.0");
        var earlier = version("0.9.1");

        // then
        assertThat(later).isGreaterThan(earlier);
        assertThat(version("1.0.0")).isGreaterThan(version("0.99.99"));
        assertThat(version("0.9.2")).isGreaterThan(earlier);
        assertThat(version("0.9.1")).isEqualByComparingTo(earlier);
    }

    @Test
    void preReleaseSortsBeforeItsRelease() {

        // given
        var candidate = version("1.0.0-rc.1");

        // then
        assertThat(candidate).isLessThan(version("1.0.0"));
        assertThat(candidate).isGreaterThan(version("0.9.9"));
        assertThat(version("1.0.0")).isGreaterThan(candidate);
        assertThat(candidate).isLessThan(version("1.0.0-rc.2"));
        assertThat(version("1.0.0-rc.10")).isGreaterThan(version("1.0.0-rc.9"));
        assertThat(version("1.0.0-rc")).isLessThan(candidate);
        assertThat(candidate).isLessThan(version("1.0.0-rc.beta"));
        assertThat(version("1.0.0-rc.beta")).isGreaterThan(candidate);
        assertThat(version("1.0.0-alpha")).isLessThan(version("1.0.0-beta"));
        assertThat(candidate.isPreRelease()).isTrue();
        assertThat(candidate).hasToString("1.0.0-rc.1");
    }

    @Test
    void unparseableTagIsSkipped() {

        // then
        assertThat(ReleaseVersion.parse("latest")).isEmpty();
        assertThat(ReleaseVersion.parse("1.2")).isEmpty();
        assertThat(ReleaseVersion.parse("1.2.3.4")).isEmpty();
        assertThat(ReleaseVersion.parse("")).isEmpty();
        assertThat(ReleaseVersion.parse(null)).isEmpty();
        assertThat(ReleaseVersion.parse("1.0.0-rc..1")).isEmpty();
        assertThat(ReleaseVersion.parse("1.0.0-.rc")).isEmpty();
        assertThat(ReleaseVersion.parse("1.0.0-rc.")).isEmpty();
        assertThat(ReleaseVersion.parse("01.0.0")).isEmpty();
    }

    private static ReleaseVersion version(String tag) {

        return ReleaseVersion.parse(tag).orElseThrow();
    }
}
