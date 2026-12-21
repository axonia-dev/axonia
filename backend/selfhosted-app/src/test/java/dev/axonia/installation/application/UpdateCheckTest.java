package dev.axonia.installation.application;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import dev.axonia.SteppableClock;
import dev.axonia.installation.application.port.out.ReleaseCatalog;
import dev.axonia.installation.application.port.out.ReleaseCatalogException;
import dev.axonia.installation.application.port.out.ReleaseCatalogException.Kind;
import dev.axonia.installation.domain.PublishedRelease;
import dev.axonia.installation.domain.ReleaseVersion;
import dev.axonia.installation.domain.RunningRelease;
import dev.axonia.installation.domain.UpdateStatus;
import dev.axonia.installation.domain.UpdateStatus.Reason;
import dev.axonia.installation.domain.UpdateStatus.State;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UpdateCheckTest {

    private static final Instant NOW = Instant.parse("2026-12-21T09:46:00Z");

    private final SteppableClock clock = new SteppableClock(NOW);

    private final FakeCatalog catalog = new FakeCatalog();

    @Test
    void latestReleaseIsCurrent() {

        // given
        catalog.answer(release("0.6.0"), release("0.7.0"));

        // when
        var actual = check("0.7.0").status();

        // then
        assertThat(actual).isEqualTo(
                new UpdateStatus(State.CURRENT, Optional.empty(), Optional.of(release("0.7.0")), 0, Optional.of(NOW)));
    }

    @Test
    void behindCountsReleasesAhead() {

        // given
        catalog.answer(release("0.7.0"), release("0.9.1"), release("0.8.0"), release("0.9.0"));

        // when
        var actual = check("0.7.0").status();

        // then
        assertThat(actual).isEqualTo(
                new UpdateStatus(State.BEHIND, Optional.empty(), Optional.of(release("0.9.1")), 3, Optional.of(NOW)));
    }

    @Test
    void latestSkipsAPreReleaseTheCatalogLetThrough() {

        // given
        catalog.answer(release("0.8.0"), release("0.9.0-rc.1"));

        // when
        var actual = check("0.7.0").status();

        // then
        assertThat(actual.latest()).contains(release("0.8.0"));
    }

    @Test
    void emptyReleaseListIsCurrent() {

        // given
        catalog.answer();

        // when
        var actual = check("0.7.0").status();

        // then
        assertThat(actual)
                .isEqualTo(new UpdateStatus(State.CURRENT, Optional.empty(), Optional.empty(), 0, Optional.of(NOW)));
    }

    @Test
    void runningAheadOfEveryReleaseIsCurrent() {

        // given
        catalog.answer(release("0.6.0"), release("0.7.0"));

        // when
        var actual = check("0.8.0").status();

        // then
        assertThat(actual.state()).isEqualTo(State.CURRENT);
        assertThat(actual.releasesAhead()).isZero();
        assertThat(actual.latest()).contains(release("0.7.0"));
    }

    @Test
    void freshSnapshotIsNotRefetched() {

        // given
        catalog.answer(release("0.7.0"));
        var check = check("0.7.0");
        check.status();
        clock.advance(Duration.ofHours(6).minusSeconds(1));

        // when
        var actual = check.status();

        // then
        assertThat(catalog.calls()).isOne();
        assertThat(actual.checkedAt()).contains(NOW);
    }

    @Test
    void staleSnapshotIsRefetched() {

        // given
        catalog.answer(release("0.7.0"));
        var check = check("0.7.0");
        check.status();
        clock.advance(Duration.ofHours(6).plusSeconds(1));
        catalog.answer(release("0.7.0"), release("0.8.0"));

        // when
        var actual = check.status();

        // then
        assertThat(catalog.calls()).isEqualTo(2);
        assertThat(actual.state()).isEqualTo(State.BEHIND);
        assertThat(actual.checkedAt()).contains(clock.instant());
    }

    @Test
    void unreachableWithoutSnapshotIsUnknown() {

        // given
        catalog.fail(Kind.UNREACHABLE);

        // when
        var actual = check("0.7.0").status();

        // then
        assertThat(actual).isEqualTo(UpdateStatus.unknown(Reason.UNREACHABLE));
        assertThat(actual.checkedAt()).isEmpty();
    }

    @Test
    void refusedWithoutSnapshotIsUnknown() {

        // given
        catalog.fail(Kind.REFUSED);

        // when
        var actual = check("0.7.0").status();

        // then
        assertThat(actual).isEqualTo(UpdateStatus.unknown(Reason.REFUSED));
    }

    @Test
    void refusedAnswerKeepsThePreviousSnapshot() {

        // given
        catalog.answer(release("0.7.0"), release("0.8.0"));
        var check = check("0.7.0");
        check.status();
        clock.advance(Duration.ofHours(7));
        catalog.fail(Kind.REFUSED);

        // when
        var actual = check.status();

        // then
        assertThat(catalog.calls()).isEqualTo(2);
        assertThat(actual).isEqualTo(
                new UpdateStatus(State.BEHIND, Optional.empty(), Optional.of(release("0.8.0")), 1, Optional.of(NOW)));
    }

    @Test
    void failureIsNotRetriedWithinTenMinutes() {

        // given
        catalog.fail(Kind.UNREACHABLE);
        var check = check("0.7.0");
        check.status();
        clock.advance(Duration.ofMinutes(5));

        // when
        var actual = check.status();

        // then
        assertThat(catalog.calls()).isOne();
        assertThat(actual).isEqualTo(UpdateStatus.unknown(Reason.UNREACHABLE));
    }

    @Test
    void failureIsRetriedAfterTenMinutes() {

        // given
        catalog.fail(Kind.REFUSED);
        var check = check("0.7.0");
        check.status();
        clock.advance(Duration.ofMinutes(10));
        catalog.answer(release("0.7.0"), release("0.8.0"));

        // when
        var actual = check.status();

        // then
        assertThat(catalog.calls()).isEqualTo(2);
        assertThat(actual.state()).isEqualTo(State.BEHIND);
        assertThat(actual.checkedAt()).contains(clock.instant());
    }

    @Test
    void failureWithAPreviousSnapshotIsNotRetriedWithinTenMinutes() {

        // given
        catalog.answer(release("0.7.0"), release("0.8.0"));
        var check = check("0.7.0");
        check.status();
        clock.advance(Duration.ofHours(7));
        catalog.fail(Kind.UNREACHABLE);
        check.status();
        clock.advance(Duration.ofMinutes(9));

        // when
        var actual = check.status();

        // then
        assertThat(catalog.calls()).isEqualTo(2);
        assertThat(actual.state()).isEqualTo(State.BEHIND);
        assertThat(actual.checkedAt()).contains(NOW);
    }

    @Test
    void concurrentReadsAfterAFailureShareOneAttempt() throws Exception {

        // given
        catalog.fail(Kind.UNREACHABLE);
        catalog.delay(Duration.ofMillis(200));
        var check = check("0.7.0");
        var start = new CountDownLatch(1);
        var statuses = new ArrayList<Future<UpdateStatus>>();

        // when
        try (var threads = Executors.newFixedThreadPool(8)) {
            for (var i = 0; i < 8; i++) {
                statuses.add(threads.submit(() -> {
                    start.await();
                    return check.status();
                }));
            }
            start.countDown();
            for (var status : statuses) {
                assertThat(status.get()).isEqualTo(UpdateStatus.unknown(Reason.UNREACHABLE));
            }
        }

        // then
        assertThat(catalog.calls()).isOne();
    }

    @Test
    void slowCatalogIsUnreachableWithinTheDeadlineForEveryCaller() throws Exception {

        // given
        catalog.fail(Kind.UNREACHABLE);
        catalog.delay(Duration.ofSeconds(5));
        var check = check("0.7.0");
        var start = new CountDownLatch(1);
        var elapsed = new ArrayList<Future<Duration>>();

        // when
        try (var threads = Executors.newFixedThreadPool(8)) {
            for (var i = 0; i < 8; i++) {
                elapsed.add(threads.submit(() -> {
                    start.await();
                    var began = System.nanoTime();
                    assertThat(check.status()).isEqualTo(UpdateStatus.unknown(Reason.UNREACHABLE));
                    return Duration.ofNanos(System.nanoTime() - began);
                }));
            }
            start.countDown();
            for (var each : elapsed) {
                assertThat(each.get()).isLessThan(Duration.ofMillis(2500));
            }
        }
        clock.advance(Duration.ofMinutes(9));
        var later = check.status();

        // then
        assertThat(catalog.calls()).isOne();
        assertThat(later).isEqualTo(UpdateStatus.unknown(Reason.UNREACHABLE));
    }

    @Test
    void slowCatalogFallsBackToThePreviousReleases() {

        // given
        catalog.answer(release("0.7.0"), release("0.8.0"));
        var check = check("0.7.0");
        check.status();
        clock.advance(Duration.ofHours(7));
        catalog.delay(Duration.ofSeconds(5));
        var began = System.nanoTime();

        // when
        var actual = check.status();

        // then
        assertThat(Duration.ofNanos(System.nanoTime() - began)).isLessThan(Duration.ofMillis(2500));
        assertThat(actual).isEqualTo(
                new UpdateStatus(State.BEHIND, Optional.empty(), Optional.of(release("0.8.0")), 1, Optional.of(NOW)));
    }

    /** Two asks stuck past their deadline hold both threads, so a third fails at once instead of queueing. */
    @Test
    void askWhileEveryThreadIsStuckFailsAtOnce() {

        // given
        catalog.answer(release("0.7.0"));
        catalog.delay(Duration.ofSeconds(10));
        var check = check("0.7.0");
        check.status();
        clock.advance(Duration.ofMinutes(10));
        check.status();
        clock.advance(Duration.ofMinutes(10));
        var began = System.nanoTime();

        // when
        var actual = check.status();

        // then
        assertThat(Duration.ofNanos(System.nanoTime() - began)).isLessThan(Duration.ofMillis(500));
        assertThat(actual).isEqualTo(UpdateStatus.unknown(Reason.UNREACHABLE));
        assertThat(catalog.calls()).isEqualTo(2);
    }

    @Test
    void programmingErrorIsNotAnUnreachableCatalog() {

        // given
        catalog.misbehave(new IllegalStateException("a bug"));
        var check = check("0.7.0");

        // then
        assertThatThrownBy(check::status).hasRootCauseInstanceOf(IllegalStateException.class);
        catalog.misbehave(null);
        catalog.answer(release("0.7.0"));
        assertThat(check.status().state()).isEqualTo(State.CURRENT);
    }

    @Test
    void disabledNeverCallsGitHub() {

        // given
        catalog.answer(release("0.8.0"));
        var check = new UpdateCheck(() -> false, () -> running("0.7.0"), catalog, clock);

        // when
        var actual = check.status();

        // then
        assertThat(actual).isEqualTo(UpdateStatus.unknown(Reason.OFF));
        assertThat(catalog.calls()).isZero();
    }

    @Test
    void unreleasedNeverCallsGitHub() {

        // given
        catalog.answer(release("0.8.0"));
        var unreleased = new RunningRelease(Optional.empty(), Optional.of("9f2c41a"), Optional.empty(), NOW);
        var check = new UpdateCheck(() -> true, () -> unreleased, catalog, clock);

        // when
        var actual = check.status();

        // then
        assertThat(actual).isEqualTo(UpdateStatus.unknown(Reason.UNRELEASED));
        assertThat(catalog.calls()).isZero();
    }

    @Test
    void concurrentStaleReadsShareOneFetch() throws Exception {

        // given
        catalog.answer(release("0.7.0"));
        var check = check("0.7.0");
        check.status();
        clock.advance(Duration.ofHours(6).plusSeconds(1));
        catalog.answer(release("0.7.0"), release("0.8.0"));
        catalog.delay(Duration.ofMillis(200));
        var start = new CountDownLatch(1);
        var statuses = new ArrayList<Future<UpdateStatus>>();

        // when
        try (var threads = Executors.newFixedThreadPool(8)) {
            for (var i = 0; i < 8; i++) {
                statuses.add(threads.submit(() -> {
                    start.await();
                    return check.status();
                }));
            }
            start.countDown();
            for (var status : statuses) {
                assertThat(status.get().state()).isEqualTo(State.BEHIND);
            }
        }

        // then
        assertThat(catalog.calls()).isEqualTo(2);
    }

    private UpdateCheck check(String running) {

        return new UpdateCheck(() -> true, () -> running(running), catalog, clock);
    }

    private static RunningRelease running(String version) {

        return new RunningRelease(ReleaseVersion.parse(version), Optional.of("9f2c41a"),
                Optional.of(Instant.parse("2026-11-18T10:00:00Z")), NOW);
    }

    private static PublishedRelease release(String version) {

        return new PublishedRelease(ReleaseVersion.parse(version).orElseThrow(), Instant.parse("2026-12-15T09:00:00Z"),
                URI.create("https://github.com/axonia-dev/axonia/releases/tag/v" + version));
    }

    private static final class FakeCatalog implements ReleaseCatalog {

        private final AtomicInteger calls = new AtomicInteger();

        private volatile List<PublishedRelease> releases = List.of();

        private volatile Kind failure;

        private volatile Duration delay = Duration.ZERO;

        private volatile RuntimeException bug;

        void answer(PublishedRelease... published) {

            releases = Arrays.asList(published);
            failure = null;
        }

        void fail(Kind kind) {

            failure = kind;
        }

        void misbehave(RuntimeException thrown) {

            bug = thrown;
        }

        void delay(Duration by) {

            delay = by;
        }

        int calls() {

            return calls.get();
        }

        @Override
        public List<PublishedRelease> published() throws ReleaseCatalogException {

            calls.incrementAndGet();
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (bug != null) {
                throw bug;
            }
            if (failure != null) {
                throw new ReleaseCatalogException(failure, new IllegalStateException("no answer"));
            }
            return releases;
        }
    }
}
