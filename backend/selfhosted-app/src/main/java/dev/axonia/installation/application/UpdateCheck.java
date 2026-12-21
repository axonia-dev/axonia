package dev.axonia.installation.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.stereotype.Service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import dev.axonia.installation.application.port.out.ReleaseCatalog;
import dev.axonia.installation.application.port.out.ReleaseCatalogException;
import dev.axonia.installation.application.port.out.RunningReleaseSource;
import dev.axonia.installation.domain.PublishedRelease;
import dev.axonia.installation.domain.ReleaseVersion;
import dev.axonia.installation.domain.UpdateStatus;
import dev.axonia.installation.domain.UpdateStatus.Reason;
import dev.axonia.installation.domain.UpdateStatus.State;
import dev.axonia.shared.api.time.ClockTicker;
import lombok.extern.slf4j.Slf4j;

/**
 * Compares the running release with the published ones. The catalog is asked again once its last answer is six hours
 * old, or ten minutes after an ask failed. One ask runs at a time, on a thread of its own, and every caller waits for
 * it at most two seconds; past that the ask counts as unreachable and the last answer stands, with the time it was
 * learned. The cache holds the ask, never the remote call, so no caller waits on a lock while GitHub is asked.
 */
@Slf4j
@Service
public class UpdateCheck {

    private static final Duration FRESHNESS = Duration.ofHours(6);

    private static final Duration RETRY_AFTER = Duration.ofMinutes(10);

    private static final Duration DEADLINE = Duration.ofSeconds(2);

    private static final int ASKS_AT_ONCE = 2;

    private static final String KEY = "published";

    private final UpdateCheckSettings settings;

    private final RunningReleaseSource running;

    private final ReleaseCatalog catalog;

    private final Clock clock;

    private final Executor asks;

    private final Cache<String, Ask> lastAsk;

    public UpdateCheck(UpdateCheckSettings settings, RunningReleaseSource running, ReleaseCatalog catalog,
            Clock clock) {

        this.settings = settings;
        this.running = running;
        this.catalog = catalog;
        this.clock = clock;
        this.asks = new ThreadPoolExecutor(0, ASKS_AT_ONCE, 1, TimeUnit.MINUTES, new SynchronousQueue<>(),
                Thread.ofPlatform().name("update-check-", 0).daemon().factory());
        this.lastAsk = Caffeine.newBuilder().maximumSize(1).ticker(new ClockTicker(clock)).executor(Runnable::run)
                .build();
    }

    public UpdateStatus status() {

        if (!settings.enabled()) {
            return UpdateStatus.unknown(Reason.OFF);
        }
        var version = running.current().version();
        if (version.isEmpty()) {
            return UpdateStatus.unknown(Reason.UNRELEASED);
        }
        var now = clock.instant();
        var ask = lastAsk.asMap().compute(KEY,
                (key, previous) -> previous != null && previous.standsAt(now) ? previous : ask(previous));
        return ask.answer().join().statusOf(version.get());
    }

    private Ask ask(Ask previous) {

        var known = Optional.ofNullable(previous).flatMap(Ask::snapshot);
        CompletableFuture<Answer> answer;
        try {
            answer = CompletableFuture.supplyAsync(() -> fetch(known), asks);
        } catch (RejectedExecutionException e) {
            answer = CompletableFuture
                    .completedFuture(failed(known, Reason.UNREACHABLE, "no free update check thread"));
        }
        return new Ask(known, answer.orTimeout(DEADLINE.toMillis(), TimeUnit.MILLISECONDS)
                .exceptionally(failure -> timedOut(known, failure)));
    }

    private Answer fetch(Optional<Snapshot> known) {

        try {
            return new Answer(Optional.of(new Snapshot(List.copyOf(catalog.published()), clock.instant())),
                    Optional.empty());
        } catch (ReleaseCatalogException e) {
            return failed(known, reasonOf(e), String.valueOf(e.getCause().getMessage()));
        }
    }

    private Answer timedOut(Optional<Snapshot> known, Throwable failure) {

        var cause = failure instanceof CompletionException ? failure.getCause() : failure;
        if (cause instanceof TimeoutException) {
            return failed(known, Reason.UNREACHABLE, "no answer within " + DEADLINE.toSeconds() + " s");
        }
        throw failure instanceof CompletionException completion ? completion : new CompletionException(cause);
    }

    private Answer failed(Optional<Snapshot> known, Reason reason, String cause) {

        log.warn("Update check failed, {}: {}", reason, cause);
        return new Answer(known, Optional.of(new Failure(reason, clock.instant())));
    }

    private static Reason reasonOf(ReleaseCatalogException failure) {

        return switch (failure.kind()) {
            case UNREACHABLE -> Reason.UNREACHABLE;
            case REFUSED -> Reason.REFUSED;
        };
    }

    /** One ask of the catalog: the releases known before it, and its answer, done or not. */
    private record Ask(Optional<Snapshot> known, CompletableFuture<Answer> answer) {

        boolean standsAt(Instant now) {

            return !answer.isDone() || !answer.isCompletedExceptionally() && answer.join().isFreshAt(now);
        }

        Optional<Snapshot> snapshot() {

            return answer.isDone() && !answer.isCompletedExceptionally() ? answer.join().snapshot() : known;
        }
    }

    /** The last releases learned, if any, and the failure of the last ask, if it failed. */
    private record Answer(Optional<Snapshot> snapshot, Optional<Failure> failure) {

        boolean isFreshAt(Instant now) {

            return failure.map(failed -> now.isBefore(failed.at().plus(RETRY_AFTER)))
                    .orElseGet(() -> now.isBefore(snapshot.orElseThrow().fetchedAt().plus(FRESHNESS)));
        }

        UpdateStatus statusOf(ReleaseVersion running) {

            return snapshot.map(known -> known.statusOf(running))
                    .orElseGet(() -> UpdateStatus.unknown(failure.orElseThrow().reason()));
        }
    }

    private record Failure(Reason reason, Instant at) {
    }

    private record Snapshot(List<PublishedRelease> releases, Instant fetchedAt) {

        UpdateStatus statusOf(ReleaseVersion running) {

            var released = releases.stream().filter(release -> !release.version().isPreRelease()).toList();
            var latest = released.stream().max(Comparator.comparing(PublishedRelease::version));
            var ahead = (int) released.stream().filter(release -> release.version().compareTo(running) > 0).count();
            var state = ahead > 0 ? State.BEHIND : State.CURRENT;
            return new UpdateStatus(state, Optional.empty(), latest, ahead, Optional.of(fetchedAt));
        }
    }
}
