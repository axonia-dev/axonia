package dev.axonia.communication.application;

import java.time.Clock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.communication.api.ChatRoomCatchUpPort;
import dev.axonia.communication.api.ChatSideState;
import dev.axonia.communication.api.MessageType;
import dev.axonia.communication.api.OutboxStatus;
import dev.axonia.communication.api.RoomCatchUp;
import dev.axonia.communication.application.port.out.CurrentUser;
import dev.axonia.communication.application.port.out.Outbox;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ChatRoomCatchUpService implements ChatRoomCatchUpPort {

    private final Outbox outbox;
    private final CurrentUser currentUser;
    private final Clock clock;

    @Override
    @Transactional
    public RoomCatchUp sendToRoom(MessageType type, String subjectRef, long destinationId) {

        var message = outbox.findMessageForSubject(type, subjectRef);
        if (message.isEmpty()) {
            return RoomCatchUp.MESSAGE_GONE;
        }
        var messageId = message.get().getId();
        var settled = outbox.chatSideOf(messageId)
                .map(side -> ChatSideState.of(side.status(), side.suppressedReason()) == ChatSideState.SETTLED)
                .orElse(false);
        if (!settled) {
            return RoomCatchUp.NOT_OFFERED;
        }
        if (outbox.armRoom(messageId, destinationId, currentUser.userId(), clock.instant())) {
            return RoomCatchUp.QUEUED;
        }
        return isStopped(messageId, destinationId) ? RoomCatchUp.NOT_OFFERED : RoomCatchUp.ALREADY_SENT;
    }

    private boolean isStopped(long messageId, long destinationId) {

        return outbox.roomRowsOf(messageId).stream().anyMatch(
                row -> row.destinationId() == destinationId && OutboxStatus.SUPPRESSED.name().equals(row.status()));
    }
}
