package dev.axonia.events.application;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.communication.api.ChatRoomCatchUpPort;
import dev.axonia.communication.api.ChatSideState;
import dev.axonia.communication.api.MessageOutcomePort;
import dev.axonia.communication.api.MessageType;
import dev.axonia.communication.api.RoomCatchUp;
import dev.axonia.communication.api.RoomOutcome;
import dev.axonia.community.api.ChatRoom;
import dev.axonia.events.api.SessionRoom;
import dev.axonia.events.api.SessionRoomState;
import dev.axonia.events.application.port.out.CommunityAccess;
import dev.axonia.events.application.port.out.CurrentUser;
import dev.axonia.events.application.port.out.OrganizationContext;
import dev.axonia.events.application.port.out.SessionStore;
import dev.axonia.events.domain.ReleasableMessage;
import dev.axonia.events.domain.SessionRecord;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.NotFoundException;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class SessionRoomService {

    private static final Map<RoomCatchUp, String> REFUSALS = Map.of(RoomCatchUp.ALREADY_SENT,
            "The room already has this message", RoomCatchUp.NOT_OFFERED, "This message is not offered to rooms",
            RoomCatchUp.MESSAGE_GONE, "The message is no longer kept");

    private final SessionStore sessionStore;
    private final SessionAuthorizer sessionAuthorizer;
    private final CommunityAccess communityAccess;
    private final CurrentUser currentUser;
    private final OrganizationContext organizationContext;
    private final MessageOutcomePort messageOutcomePort;
    private final ChatRoomCatchUpPort chatRoomCatchUpPort;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<SessionRoom> rooms(String slug, Long sessionId, String type) {

        var message = ReleasableMessage.of(type);
        var session = authorizedSession(slug, sessionId);
        return roomsOf(session, message);
    }

    @Transactional
    public List<SessionRoom> send(String slug, Long sessionId, String type, long destinationId) {

        var message = ReleasableMessage.of(type);
        var session = authorizedSession(slug, sessionId);
        if (communityAccess.chatRooms(session.getCommunityId()).stream()
                .noneMatch(room -> room.id() == destinationId)) {
            throw new NotFoundException("Room not found: " + destinationId);
        }
        if (isClosed(session, message)) {
            throw new ConflictException("SESSION_STARTED", "The session is no longer ahead");
        }
        var result = chatRoomCatchUpPort.sendToRoom(message.type(), String.valueOf(sessionId), destinationId);
        if (result != RoomCatchUp.QUEUED) {
            throw new ConflictException(result.name(), REFUSALS.get(result));
        }
        return roomsOf(session, message);
    }

    private SessionRecord authorizedSession(String slug, Long sessionId) {

        var communityId = communityAccess.communityIdForSlug(slug);
        var session = sessionStore.findByOrganizationIdAndId(organizationContext.organizationId(), sessionId)
                .orElseThrow(() -> new NotFoundException("Session not found: " + sessionId));
        sessionAuthorizer.requireCommunityMatches(session, communityId);
        sessionAuthorizer.requireCommunicationManager(session, currentUser.userId());
        return session;
    }

    private List<SessionRoom> roomsOf(SessionRecord session, ReleasableMessage message) {

        var rooms = communityAccess.chatRooms(session.getCommunityId());
        if (rooms.isEmpty()) {
            return List.of();
        }
        var subject = String.valueOf(session.getId());
        var side = messageOutcomePort.chatSideFor(message.type(), subject);
        var outcomes = messageOutcomePort.roomOutcomesFor(message.type(), subject).stream()
                .collect(Collectors.toMap(RoomOutcome::destinationId, Function.identity()));
        var postable = !isClosed(session, message);
        return rooms.stream().map(room -> toSessionRoom(room, side, outcomes, postable)).toList();
    }

    private boolean isClosed(SessionRecord session, ReleasableMessage message) {

        return MessageType.SESSION_UPCOMING.equals(message.type()) && !UpcomingReleaseWindow.isOpen(session, clock);
    }

    private static SessionRoom toSessionRoom(ChatRoom room, ChatSideState side, Map<Long, RoomOutcome> outcomes,
            boolean postable) {

        var outcome = outcomes.get(room.id());
        var state = SessionRoomStates.of(side, outcome, postable);
        var sentAt = state == SessionRoomState.SENT ? outcome.sentAt() : null;
        return new SessionRoom(room.id(), room.name(), state, sentAt);
    }
}
