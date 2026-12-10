package dev.axonia.events.application;

import dev.axonia.communication.api.ChatSideState;
import dev.axonia.communication.api.RoomOutcome;
import dev.axonia.communication.api.SuppressionReason;
import dev.axonia.events.api.SessionRoomState;

final class SessionRoomStates {

    private SessionRoomStates() {
    }

    static SessionRoomState of(ChatSideState side, RoomOutcome outcome, boolean postable) {

        var state = switch (side) {
            case NONE, STOPPED -> SessionRoomState.NOT_SENT;
            case PENDING -> SessionRoomState.SENDING;
            case SETTLED -> settled(outcome);
        };
        return postable || !isOffer(state) ? state : SessionRoomState.NOT_SENT;
    }

    private static boolean isOffer(SessionRoomState state) {

        return state == SessionRoomState.SEND_NOW || state == SessionRoomState.SEND_AGAIN;
    }

    private static SessionRoomState settled(RoomOutcome outcome) {

        if (outcome == null) {
            return SessionRoomState.SEND_NOW;
        }
        return switch (outcome.status()) {
            case SENT -> SessionRoomState.SENT;
            case PENDING, SENDING, FAILED -> SessionRoomState.SENDING;
            case ABANDONED -> SessionRoomState.SEND_AGAIN;
            case SUPPRESSED -> outcome.reason() == SuppressionReason.DESTINATION_BROKEN
                    ? SessionRoomState.SEND_AGAIN
                    : SessionRoomState.NOT_SENT;
        };
    }
}
