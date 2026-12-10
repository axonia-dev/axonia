package dev.axonia.events.application;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import dev.axonia.communication.api.ChatSideState;
import dev.axonia.communication.api.OutboxStatus;
import dev.axonia.communication.api.RoomOutcome;
import dev.axonia.communication.api.SuppressionReason;
import dev.axonia.events.api.SessionRoomState;

import static org.assertj.core.api.Assertions.assertThat;

class SessionRoomStatesTest {

    private static RoomOutcome outcome(OutboxStatus status, SuppressionReason reason) {

        return new RoomOutcome(1L, status, reason, Instant.parse("2026-12-09T10:00:00Z"));
    }

    private static SessionRoomState settled(RoomOutcome outcome, boolean postable) {

        return SessionRoomStates.of(ChatSideState.SETTLED, outcome, postable);
    }

    @Test
    void aSideThatIsNotSettled() {

        assertThat(SessionRoomStates.of(ChatSideState.NONE, null, true)).isEqualTo(SessionRoomState.NOT_SENT);
        assertThat(SessionRoomStates.of(ChatSideState.STOPPED, null, true)).isEqualTo(SessionRoomState.NOT_SENT);
        assertThat(SessionRoomStates.of(ChatSideState.PENDING, null, true)).isEqualTo(SessionRoomState.SENDING);
    }

    @Test
    void aSettledRoomReadsFromItsOwnDelivery() {

        assertThat(settled(null, true)).isEqualTo(SessionRoomState.SEND_NOW);
        assertThat(settled(outcome(OutboxStatus.SENT, null), true)).isEqualTo(SessionRoomState.SENT);
        assertThat(settled(outcome(OutboxStatus.PENDING, null), true)).isEqualTo(SessionRoomState.SENDING);
        assertThat(settled(outcome(OutboxStatus.SENDING, null), true)).isEqualTo(SessionRoomState.SENDING);
        assertThat(settled(outcome(OutboxStatus.FAILED, null), true)).isEqualTo(SessionRoomState.SENDING);
        assertThat(settled(outcome(OutboxStatus.ABANDONED, null), true)).isEqualTo(SessionRoomState.SEND_AGAIN);
        assertThat(settled(outcome(OutboxStatus.SUPPRESSED, SuppressionReason.DESTINATION_BROKEN), true))
                .isEqualTo(SessionRoomState.SEND_AGAIN);
    }

    @Test
    void aRoomStoppedForAnyOtherReasonIsNotSent() {

        for (var reason : new SuppressionReason[]{SuppressionReason.ORGANIZATION_OFF, SuppressionReason.SUBJECT_OFF,
                SuppressionReason.NO_DESTINATION}) {
            assertThat(settled(outcome(OutboxStatus.SUPPRESSED, reason), true)).as(reason.name())
                    .isEqualTo(SessionRoomState.NOT_SENT);
        }
    }

    @Test
    void offersAreWithdrawnWhenNotPostableButSentAndSendingStay() {

        assertThat(settled(null, false)).isEqualTo(SessionRoomState.NOT_SENT);
        assertThat(settled(outcome(OutboxStatus.ABANDONED, null), false)).isEqualTo(SessionRoomState.NOT_SENT);
        assertThat(settled(outcome(OutboxStatus.SENT, null), false)).isEqualTo(SessionRoomState.SENT);
        assertThat(settled(outcome(OutboxStatus.PENDING, null), false)).isEqualTo(SessionRoomState.SENDING);
    }
}
