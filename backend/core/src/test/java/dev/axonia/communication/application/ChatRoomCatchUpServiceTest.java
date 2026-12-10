package dev.axonia.communication.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import dev.axonia.communication.api.MessageType;
import dev.axonia.communication.api.RoomCatchUp;
import dev.axonia.communication.application.port.out.CurrentUser;
import dev.axonia.communication.application.port.out.Outbox;
import dev.axonia.communication.application.port.out.Outbox.ChatSide;
import dev.axonia.communication.application.port.out.Outbox.RoomRow;
import dev.axonia.communication.domain.OutboxMessage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatRoomCatchUpServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final long MESSAGE = 5L;
    private static final long ROOM = 9L;

    @Mock
    private Outbox outbox;
    @Mock
    private CurrentUser currentUser;

    private ChatRoomCatchUpService service() {

        return new ChatRoomCatchUpService(outbox, currentUser, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private void givenMessage(String facts) {

        when(outbox.findMessageForSubject(MessageType.SESSION_WRAP_UP, "7"))
                .thenReturn(Optional.of(OutboxMessage.builder().id(MESSAGE).facts(facts).build()));
    }

    private RoomCatchUp send() {

        return service().sendToRoom(MessageType.SESSION_WRAP_UP, "7", ROOM);
    }

    @Test
    void noMessage_isMessageGone() {

        when(outbox.findMessageForSubject(MessageType.SESSION_WRAP_UP, "7")).thenReturn(Optional.empty());

        assertThat(send()).isEqualTo(RoomCatchUp.MESSAGE_GONE);
        verify(outbox, never()).armRoom(anyLong(), anyLong(), any(), any());
    }

    @Test
    void noPlaceholder_isNotOffered() {

        givenMessage("{}");
        when(outbox.chatSideOf(MESSAGE)).thenReturn(Optional.empty());

        assertThat(send()).isEqualTo(RoomCatchUp.NOT_OFFERED);
    }

    @Test
    void placeholderPending_isNotOffered() {

        givenMessage("{}");
        when(outbox.chatSideOf(MESSAGE)).thenReturn(Optional.of(new ChatSide("PENDING", null)));

        assertThat(send()).isEqualTo(RoomCatchUp.NOT_OFFERED);
    }

    @Test
    void placeholderStoppedByOrganizationOff_isNotOffered() {

        givenMessage("{}");
        when(outbox.chatSideOf(MESSAGE)).thenReturn(Optional.of(new ChatSide("SUPPRESSED", "ORGANIZATION_OFF")));

        assertThat(send()).isEqualTo(RoomCatchUp.NOT_OFFERED);
    }

    @Test
    void placeholderStoppedBySubjectOff_isNotOffered() {

        givenMessage("{}");
        when(outbox.chatSideOf(MESSAGE)).thenReturn(Optional.of(new ChatSide("SUPPRESSED", "SUBJECT_OFF")));

        assertThat(send()).isEqualTo(RoomCatchUp.NOT_OFFERED);
    }

    @Test
    void settled_andArmed_isQueued_withTheCurrentUserAsRequester() {

        givenMessage("{}");
        when(outbox.chatSideOf(MESSAGE)).thenReturn(Optional.of(new ChatSide("SUPPRESSED", "EXPANDED")));
        when(currentUser.userId()).thenReturn("leader-1");
        when(outbox.armRoom(MESSAGE, ROOM, "leader-1", NOW)).thenReturn(true);

        assertThat(send()).isEqualTo(RoomCatchUp.QUEUED);
    }

    @Test
    void settled_andRoomStoppedBySwitch_isNotOffered() {

        givenMessage("{}");
        when(outbox.chatSideOf(MESSAGE)).thenReturn(Optional.of(new ChatSide("SUPPRESSED", "EXPANDED")));
        when(currentUser.userId()).thenReturn("leader-1");
        when(outbox.armRoom(MESSAGE, ROOM, "leader-1", NOW)).thenReturn(false);
        when(outbox.roomRowsOf(MESSAGE)).thenReturn(
                List.of(new RoomRow(8L, "SENT", null, NOW), new RoomRow(ROOM, "SUPPRESSED", "ORGANIZATION_OFF", null)));

        assertThat(send()).isEqualTo(RoomCatchUp.NOT_OFFERED);
    }

    @Test
    void settled_andNotArmed_isAlreadySent() {

        givenMessage("{}");
        when(outbox.chatSideOf(MESSAGE)).thenReturn(Optional.of(new ChatSide("SUPPRESSED", "NO_DESTINATION")));
        when(currentUser.userId()).thenReturn("leader-1");
        when(outbox.armRoom(MESSAGE, ROOM, "leader-1", NOW)).thenReturn(false);
        when(outbox.roomRowsOf(MESSAGE)).thenReturn(List.of(new RoomRow(ROOM, "SENT", null, NOW)));

        assertThat(send()).isEqualTo(RoomCatchUp.ALREADY_SENT);
    }
}
