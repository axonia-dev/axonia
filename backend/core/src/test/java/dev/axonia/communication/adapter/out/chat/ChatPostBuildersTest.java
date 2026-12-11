package dev.axonia.communication.adapter.out.chat;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.axonia.communication.adapter.out.chat.ChatPost.Item;
import dev.axonia.communication.adapter.out.chat.ChatPost.Link;
import dev.axonia.communication.adapter.out.chat.ChatPost.Section;
import dev.axonia.communication.api.MessageType;
import dev.axonia.communication.application.note.NoteParser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChatPostBuildersTest {

    private static final Map<String, Object> SENDER = Map.of("name", "Backend Guild", "initials", "BG",
            "tintBackground", "#3b1e54", "tintForeground", "#ffffff");

    private final ChatPostBuilders sut = new ChatPostBuilders();

    @Test
    void upcoming_leadsWithTheSessionAndInvitesToTheOpenSlots() {

        var post = sut.build(readBack("session_upcoming"),
                Map.of("sessionTitle", "Event sourcing in anger", "scheduledAt", Instant.parse("2026-09-01T16:00:00Z"),
                        "sessionUrl", "https://axonia.example/s/1", "openSlotCount", 2, "talks",
                        List.of(Map.of("title", "Event sourcing in anger", "presenter", "Ada")), "sender", SENDER));

        assertThat(post.sender()).isEqualTo("Backend Guild");
        assertThat(post.headline()).isEqualTo("Event sourcing in anger");
        assertThat(post.whenLine()).contains("1 September 2026");
        assertThat(post.sections()).containsExactly(
                new Section("Talks", List.of(Item.builder().text("Event sourcing in anger").caption("Ada").build())));
        assertThat(post.facts()).containsExactly(Map.entry("Open slots", "2"));
        assertThat(post.action()).isEqualTo(new Link("View the session", "https://axonia.example/s/1"));
        assertThat(post.secondaryAction()).isNull();
    }

    @Test
    void wrapUp_carriesTheFollowUpNoteTheRecordingAndTheAttendance() {

        var post = sut.build(readBack("session_wrap_up"),
                Map.of("sessionTitle", "Event sourcing in anger", "scheduledAt", Instant.parse("2026-09-01T16:00:00Z"),
                        "sessionUrl", "https://axonia.example/s/1", "followUpNotes", "We agreed to spike it.",
                        "recordingUrl", "https://rec.example/1", "attendeeCount", 24, "talks",
                        List.of(Map.of("title", "Event sourcing in anger", "presenter", "Ada")), "sender", SENDER));

        assertThat(post.note()).isEqualTo(NoteParser.parse("We agreed to spike it."));
        assertThat(post.secondaryAction()).isEqualTo(new Link("Watch the recording", "https://rec.example/1"));
        assertThat(post.facts()).contains(Map.entry("Attended", "24"));
        assertThat(post.action()).isEqualTo(new Link("View the wrap-up", "https://axonia.example/s/1"));
    }

    @Test
    void anOpenTalkIsNamedAloneAndAnEmptyRoomIsNoAttendance() {

        var post = sut.build(readBack("session_wrap_up"),
                Map.of("sessionTitle", "Untitled", "scheduledAt", Instant.parse("2026-09-01T16:00:00Z"), "sessionUrl",
                        "https://axonia.example/s/1", "attendeeCount", 0, "talks",
                        List.of(Map.of("title", "Open floor")), "sender", SENDER));

        assertThat(post.sections())
                .containsExactly(new Section("Talks", List.of(Item.builder().text("Open floor").build())));
        assertThat(post.facts()).doesNotContainKey("Attended");
    }

    @Test
    void aFactThatIsAbsentProducesNoDetailRatherThanAnEmptyOne() {

        var post = sut.build(readBack("session_wrap_up"),
                Map.of("sessionTitle", "Untitled", "scheduledAt", Instant.parse("2026-09-01T16:00:00Z"), "sessionUrl",
                        "https://axonia.example/s/1", "talks", List.of(), "sender", SENDER));

        assertThat(post.note()).isNull();
        assertThat(post.secondaryAction()).isNull();
        assertThat(post.sections()).isEmpty();
        assertThat(post.facts()).isEmpty();
    }

    @Test
    void wrapUp_asksHowItWasUntilTheFeedbackWindowCloses() {

        // given
        var facts = Map.<String, Object>of("sessionTitle", "Event sourcing in anger", "scheduledAt",
                Instant.parse("2026-11-06T16:00:00Z"), "timeZone", "Europe/Berlin", "sessionUrl",
                "https://axonia.example/s/1", "feedbackClosesAt", Instant.parse("2026-11-13T12:00:00Z"), "sender",
                SENDER);

        // when
        var post = sut.build(readBack("session_wrap_up"), facts);

        // then
        assertThat(post.facts()).containsEntry("How was it?", "Open until 13 Nov");
        assertThat(post.action().url()).isEqualTo("https://axonia.example/s/1");
    }

    @Test
    void wrapUp_carriesSessionLevelResourcesAsLinksNamedByTheirTitle() {

        var post = sut.build(readBack("session_wrap_up"),
                Map.of("sessionTitle", "Event sourcing in anger", "scheduledAt", Instant.parse("2026-09-01T16:00:00Z"),
                        "sessionUrl", "https://axonia.example/s/1", "talks", List.of(), "sender", SENDER, "resources",
                        List.of(Map.of("title", "Session notes", "url", "https://axonia.example/notes/1"),
                                Map.of("url", "https://axonia.example/notes/2"), Map.of("url", "ftp://x.example/3"),
                                "not a resource")));

        assertThat(post.sections()).containsExactly(new Section("Resources",
                List.of(Item.builder().text("Session notes").url("https://axonia.example/notes/1").build(), Item
                        .builder().text("https://axonia.example/notes/2").url("https://axonia.example/notes/2").build(),
                        Item.builder().text("ftp://x.example/3").build())));
    }

    @Test
    void aResourceWithNoUrlIsDroppedAndLeavesNoResourcesRowWhenItWasTheOnlyOne() {

        var post = sut.build(readBack("session_wrap_up"),
                Map.of("sessionTitle", "Event sourcing in anger", "scheduledAt", Instant.parse("2026-09-01T16:00:00Z"),
                        "sessionUrl", "https://axonia.example/s/1", "talks", List.of(), "sender", SENDER, "resources",
                        List.of(Map.of("title", "x"))));

        assertThat(post.sections()).isEmpty();
    }

    @Test
    void aRecordingThatIsNotAWebAddressOffersNoButton() {

        var post = sut.build(readBack("session_wrap_up"), Map.of("sessionTitle", "Event sourcing in anger",
                "sessionUrl", "https://axonia.example/s/1", "recordingUrl", "javascript:alert(1)", "sender", SENDER));

        assertThat(post.secondaryAction()).isNull();
    }

    @Test
    void aFactsMapWithNoResourcesEntryProducesNoResourcesDetail() {

        var post = sut.build(readBack("session_wrap_up"),
                Map.of("sessionTitle", "Event sourcing in anger", "scheduledAt", Instant.parse("2026-09-01T16:00:00Z"),
                        "sessionUrl", "https://axonia.example/s/1", "talks", List.of(), "sender", SENDER));

        assertThat(post.sections()).isEmpty();
    }

    @Test
    void aSessionWithNoTitleAnywhereFallsBackToTheSameCopyTheMailShellUses() {

        var post = sut.build(readBack("session_upcoming"), Map.of("scheduledAt", Instant.parse("2026-09-01T16:00:00Z"),
                "sessionUrl", "https://axonia.example/s/1", "talks", List.of(), "sender", SENDER));

        assertThat(post.headline()).isEqualTo("This session");
    }

    @Test
    void aFactsMapWithNoTalksEntryProducesNoTalksDetail() {

        var post = sut.build(readBack("session_upcoming"),
                Map.of("sessionTitle", "Event sourcing in anger", "scheduledAt", Instant.parse("2026-09-01T16:00:00Z"),
                        "sessionUrl", "https://axonia.example/s/1", "sender", SENDER));

        assertThat(post.sections()).isEmpty();
    }

    @Test
    void aTalkWhoseTitleIsAbsentIsDroppedFromTheTalks() {

        var post = sut.build(readBack("session_upcoming"), Map.of("sessionTitle", "Event sourcing in anger",
                "scheduledAt", Instant.parse("2026-09-01T16:00:00Z"), "sessionUrl", "https://axonia.example/s/1",
                "talks",
                List.of(Map.of("title", "Event sourcing in anger", "presenter", "Ada"), Map.of("presenter", "Grace")),
                "sender", SENDER));

        assertThat(post.sections()).containsExactly(
                new Section("Talks", List.of(Item.builder().text("Event sourcing in anger").caption("Ada").build())));
    }

    /**
     * The guard inside the shared when-line read, exercised from this side. A post is built from whatever a stored
     * outbox row happens to carry, and a row with no {@code scheduledAt} must produce a card with no when line at all
     * rather than a dangling "Held " with nothing after it, and certainly rather than a throw on the drain tick.
     */
    @Test
    void aPostWithNoScheduledInstantHasNoWhenLineRatherThanADanglingPrefix() {

        var wrapUp = sut.build(readBack("session_wrap_up"), Map.of("sessionTitle", "Event sourcing in anger",
                "sessionUrl", "https://axonia.example/s/1", "sender", SENDER));
        var upcoming = sut.build(readBack("session_upcoming"), Map.of("sessionTitle", "Event sourcing in anger",
                "sessionUrl", "https://axonia.example/s/1", "sender", SENDER));

        assertThat(wrapUp.whenLine()).isNull();
        assertThat(upcoming.whenLine()).isNull();
        assertThat(wrapUp.headline()).isEqualTo("Event sourcing in anger");
    }

    /**
     * An untimed occurrence of a series with no zone fact on the row. The instant is read on UTC, which is what a
     * series carrying no zone of its own was backfilled to, so the day named is still the day on the schedule.
     */
    @Test
    void anUntimedPostWithNoZoneFactNamesTheDayOnUtc() {

        var post = sut.build(readBack("session_upcoming"),
                Map.of("sessionTitle", "Event sourcing in anger", "scheduledAt", Instant.parse("2026-09-01T00:00:00Z"),
                        "hasTime", false, "sessionUrl", "https://axonia.example/s/1", "sender", SENDER));

        assertThat(post.whenLine()).isEqualTo("Happening 1 September 2026");
    }

    @Test
    void build_rejectsAMessageTypeThatNeverPostsToAChannel() {

        assertThatThrownBy(() -> sut.build(readBack("session_awaiting_close"), Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("session_awaiting_close does not post to a channel");
        assertThatThrownBy(() -> sut.build(readBack("organization_roundup"), Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("organization_roundup does not post to a channel");
    }

    /** The type as every production caller hands it over: parsed from a stored or signed code, not the constant. */
    private static MessageType readBack(String code) {

        return MessageType.parse(code).orElseThrow();
    }
}
