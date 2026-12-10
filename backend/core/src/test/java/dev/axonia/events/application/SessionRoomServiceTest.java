package dev.axonia.events.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.communication.api.ChatRoomCatchUpPort;
import dev.axonia.communication.api.ChatSideState;
import dev.axonia.communication.api.MessageOutcomePort;
import dev.axonia.communication.api.MessageType;
import dev.axonia.communication.api.OutboxStatus;
import dev.axonia.communication.api.RoomCatchUp;
import dev.axonia.communication.api.RoomOutcome;
import dev.axonia.communication.api.SuppressionReason;
import dev.axonia.community.api.ChatRoom;
import dev.axonia.events.api.SessionRoom;
import dev.axonia.events.api.SessionRoomState;
import dev.axonia.events.application.port.out.CommunityAccess;
import dev.axonia.events.application.port.out.CurrentUser;
import dev.axonia.events.application.port.out.OrganizationContext;
import dev.axonia.events.application.port.out.SessionStore;
import dev.axonia.events.domain.SessionRecord;
import dev.axonia.events.domain.SessionRecordMother;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.error.ValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@MockitoSettings
class SessionRoomServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final Instant SENT_AT = Instant.parse("2026-12-09T10:00:00Z");
    private static final String WRAP_UP = "session_wrap_up";
    private static final String UPCOMING = "session_upcoming";
    private static final long COMMUNITY = 7L;
    private static final long SESSION = 42L;

    @Mock
    private SessionStore sessionStore;
    @Mock
    private SessionAuthorizer sessionAuthorizer;
    @Mock
    private CommunityAccess communityAccess;
    @Mock
    private CurrentUser currentUser;
    @Mock
    private OrganizationContext organizationContext;
    @Mock
    private MessageOutcomePort messageOutcomePort;
    @Mock
    private ChatRoomCatchUpPort catchUpPort;

    private SessionRoomService sut;

    @BeforeEach
    void wire() {

        sut = new SessionRoomService(sessionStore, sessionAuthorizer, communityAccess, currentUser, organizationContext,
                messageOutcomePort, catchUpPort, Clock.fixed(NOW, ZoneOffset.UTC));
        lenient().when(organizationContext.organizationId()).thenReturn("default");
        lenient().when(currentUser.userId()).thenReturn("orga");
        lenient().when(communityAccess.communityIdForSlug("frontend")).thenReturn(COMMUNITY);
        lenient().when(communityAccess.chatRooms(COMMUNITY)).thenReturn(List.of(new ChatRoom(1L, "#one")));
    }

    private void givenSession(Instant scheduledAt) {

        givenSession("SCHEDULED", scheduledAt);
    }

    private void givenSession(String status, Instant scheduledAt) {

        SessionRecord session = SessionRecordMother.any().id(SESSION).communityId(COMMUNITY).status(status)
                .scheduledAt(scheduledAt).build();
        when(sessionStore.findByOrganizationIdAndId("default", SESSION)).thenReturn(Optional.of(session));
    }

    private void givenOutcome(MessageType type, ChatSideState side, RoomOutcome... outcomes) {

        when(messageOutcomePort.chatSideFor(type, "42")).thenReturn(side);
        when(messageOutcomePort.roomOutcomesFor(type, "42")).thenReturn(List.of(outcomes));
    }

    private static RoomOutcome outcome(OutboxStatus status, SuppressionReason reason) {

        return new RoomOutcome(1L, status, reason, status == OutboxStatus.SENT ? SENT_AT : null);
    }

    private SessionRoom onlyRoom(List<SessionRoom> rooms) {

        assertThat(rooms).hasSize(1);
        return rooms.getFirst();
    }

    private SessionRoomState wrapUpState() {

        return onlyRoom(sut.rooms("frontend", SESSION, WRAP_UP)).state();
    }

    @Test
    void roomWithNoDelivery_isSendNow() {

        givenSession(NOW.minusSeconds(3600));
        givenOutcome(MessageType.SESSION_WRAP_UP, ChatSideState.SETTLED);

        var room = onlyRoom(sut.rooms("frontend", SESSION, WRAP_UP));

        assertThat(room).isEqualTo(new SessionRoom(1L, "#one", SessionRoomState.SEND_NOW, null));
    }

    @Test
    void roomBroken_isSendAgain() {

        givenSession(NOW.minusSeconds(3600));
        givenOutcome(MessageType.SESSION_WRAP_UP, ChatSideState.SETTLED,
                outcome(OutboxStatus.SUPPRESSED, SuppressionReason.DESTINATION_BROKEN));

        assertThat(wrapUpState()).isEqualTo(SessionRoomState.SEND_AGAIN);
    }

    @Test
    void roomAbandoned_isSendAgain() {

        givenSession(NOW.minusSeconds(3600));
        givenOutcome(MessageType.SESSION_WRAP_UP, ChatSideState.SETTLED, outcome(OutboxStatus.ABANDONED, null));

        assertThat(wrapUpState()).isEqualTo(SessionRoomState.SEND_AGAIN);
    }

    @Test
    void roomPendingSendingOrFailed_isSending() {

        givenSession(NOW.minusSeconds(3600));
        for (var status : List.of(OutboxStatus.PENDING, OutboxStatus.SENDING, OutboxStatus.FAILED)) {
            givenOutcome(MessageType.SESSION_WRAP_UP, ChatSideState.SETTLED, outcome(status, null));

            assertThat(wrapUpState()).as(status.name()).isEqualTo(SessionRoomState.SENDING);
        }
    }

    @Test
    void roomSent_isSentWithTheTime() {

        givenSession(NOW.minusSeconds(3600));
        givenOutcome(MessageType.SESSION_WRAP_UP, ChatSideState.SETTLED, outcome(OutboxStatus.SENT, null));

        var room = onlyRoom(sut.rooms("frontend", SESSION, WRAP_UP));

        assertThat(room.state()).isEqualTo(SessionRoomState.SENT);
        assertThat(room.sentAt()).isEqualTo(SENT_AT);
    }

    @Test
    void roomStoppedForAnotherReason_isNotSent() {

        givenSession(NOW.minusSeconds(3600));
        givenOutcome(MessageType.SESSION_WRAP_UP, ChatSideState.SETTLED,
                outcome(OutboxStatus.SUPPRESSED, SuppressionReason.SUBJECT_OFF));

        assertThat(wrapUpState()).isEqualTo(SessionRoomState.NOT_SENT);
    }

    @Test
    void chatSideStoppedOrNone_everyRoomIsNotSent() {

        givenSession(NOW.minusSeconds(3600));
        for (var side : List.of(ChatSideState.STOPPED, ChatSideState.NONE)) {
            givenOutcome(MessageType.SESSION_WRAP_UP, side);

            assertThat(wrapUpState()).as(side.name()).isEqualTo(SessionRoomState.NOT_SENT);
        }
    }

    @Test
    void chatSidePending_everyRoomIsSending() {

        givenSession(NOW.minusSeconds(3600));
        givenOutcome(MessageType.SESSION_WRAP_UP, ChatSideState.PENDING);

        assertThat(wrapUpState()).isEqualTo(SessionRoomState.SENDING);
    }

    @Test
    void reminderAfterStart_postableStatesBecomeNotSent() {

        givenSession(NOW.minusSeconds(60));
        givenOutcome(MessageType.SESSION_UPCOMING, ChatSideState.SETTLED);
        assertThat(onlyRoom(sut.rooms("frontend", SESSION, UPCOMING)).state()).isEqualTo(SessionRoomState.NOT_SENT);

        givenOutcome(MessageType.SESSION_UPCOMING, ChatSideState.SETTLED, outcome(OutboxStatus.ABANDONED, null));
        assertThat(onlyRoom(sut.rooms("frontend", SESSION, UPCOMING)).state()).isEqualTo(SessionRoomState.NOT_SENT);

        givenOutcome(MessageType.SESSION_UPCOMING, ChatSideState.SETTLED,
                outcome(OutboxStatus.SUPPRESSED, SuppressionReason.DESTINATION_BROKEN));
        assertThat(onlyRoom(sut.rooms("frontend", SESSION, UPCOMING)).state()).isEqualTo(SessionRoomState.NOT_SENT);
    }

    @Test
    void reminderBeforeStart_isPostable() {

        givenSession(NOW.plusSeconds(60));
        givenOutcome(MessageType.SESSION_UPCOMING, ChatSideState.SETTLED);

        assertThat(onlyRoom(sut.rooms("frontend", SESSION, UPCOMING)).state()).isEqualTo(SessionRoomState.SEND_NOW);
    }

    @Test
    void reminderOfACancelledSession_isNotSent() {

        givenSession("CANCELLED", NOW.plusSeconds(3600));
        givenOutcome(MessageType.SESSION_UPCOMING, ChatSideState.SETTLED);

        assertThat(onlyRoom(sut.rooms("frontend", SESSION, UPCOMING)).state()).isEqualTo(SessionRoomState.NOT_SENT);
    }

    @Test
    void wrapUpOfAHeldSession_isPostable() {

        givenSession("HELD", NOW.minusSeconds(3600));
        givenOutcome(MessageType.SESSION_WRAP_UP, ChatSideState.SETTLED);

        assertThat(wrapUpState()).isEqualTo(SessionRoomState.SEND_NOW);
    }

    @Test
    void post_reminderOfACancelledSession_isRefused() {

        givenSession("CANCELLED", NOW.plusSeconds(3600));

        assertThatThrownBy(() -> sut.send("frontend", SESSION, UPCOMING, 1L)).isInstanceOf(ConflictException.class)
                .extracting(error -> ((ConflictException) error).getCode()).isEqualTo("SESSION_STARTED");
        verify(catchUpPort, never()).sendToRoom(any(), any(), anyLong());
    }

    @Test
    void sessionWithoutATime_reminderIsNotPostable() {

        givenSession(null);
        givenOutcome(MessageType.SESSION_UPCOMING, ChatSideState.SETTLED);

        assertThat(onlyRoom(sut.rooms("frontend", SESSION, UPCOMING)).state()).isEqualTo(SessionRoomState.NOT_SENT);
    }

    @Test
    void noRooms_returnsEmptyList() {

        givenSession(NOW);
        when(communityAccess.chatRooms(COMMUNITY)).thenReturn(List.of());

        assertThat(sut.rooms("frontend", SESSION, WRAP_UP)).isEmpty();
        verify(messageOutcomePort, never()).chatSideFor(any(), any());
    }

    @Test
    void anUnsupportedType_isRefused() {

        assertThatThrownBy(() -> sut.rooms("frontend", SESSION, "session_roundup"))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void anUnknownSession_isNotFound() {

        when(sessionStore.findByOrganizationIdAndId("default", SESSION)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> sut.rooms("frontend", SESSION, WRAP_UP)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void aCallerWithoutTheCommunicationFloor_isRefused() {

        givenSession(NOW);
        doThrow(new ForbiddenException("no")).when(sessionAuthorizer).requireCommunicationManager(any(), any());

        assertThatThrownBy(() -> sut.send("frontend", SESSION, WRAP_UP, 1L)).isInstanceOf(ForbiddenException.class);
        verify(catchUpPort, never()).sendToRoom(any(), any(), anyLong());
    }

    @Test
    void post_unknownRoom_is404() {

        givenSession(NOW.minusSeconds(3600));

        assertThatThrownBy(() -> sut.send("frontend", SESSION, WRAP_UP, 99L)).isInstanceOf(NotFoundException.class);
        verify(catchUpPort, never()).sendToRoom(any(), any(), anyLong());
    }

    @Test
    void post_reminderAtItsStartInstant_isSessionStarted() {

        givenSession(NOW);

        assertThatThrownBy(() -> sut.send("frontend", SESSION, UPCOMING, 1L)).isInstanceOf(ConflictException.class)
                .extracting(error -> ((ConflictException) error).getCode()).isEqualTo("SESSION_STARTED");
        verify(catchUpPort, never()).sendToRoom(any(), any(), anyLong());
    }

    @Test
    void post_mapsEachRefusalToAConflictCode() {

        givenSession(NOW.minusSeconds(3600));
        for (var refusal : List.of(RoomCatchUp.ALREADY_SENT, RoomCatchUp.NOT_OFFERED, RoomCatchUp.MESSAGE_GONE)) {
            when(catchUpPort.sendToRoom(MessageType.SESSION_WRAP_UP, "42", 1L)).thenReturn(refusal);

            assertThatThrownBy(() -> sut.send("frontend", SESSION, WRAP_UP, 1L)).isInstanceOf(ConflictException.class)
                    .extracting(error -> ((ConflictException) error).getCode()).isEqualTo(refusal.name());
        }
    }

    @Test
    void post_queued_returnsTheRefreshedRooms() {

        givenSession(NOW.minusSeconds(3600));
        when(catchUpPort.sendToRoom(MessageType.SESSION_WRAP_UP, "42", 1L)).thenReturn(RoomCatchUp.QUEUED);
        givenOutcome(MessageType.SESSION_WRAP_UP, ChatSideState.SETTLED, outcome(OutboxStatus.PENDING, null));

        var rooms = sut.send("frontend", SESSION, WRAP_UP, 1L);

        assertThat(onlyRoom(rooms).state()).isEqualTo(SessionRoomState.SENDING);
    }
}
