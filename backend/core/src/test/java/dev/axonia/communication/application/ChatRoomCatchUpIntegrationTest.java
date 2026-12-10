package dev.axonia.communication.application;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

import dev.axonia.CoreSpringBootTest;
import dev.axonia.communication.adapter.out.chat.ChatTransport;
import dev.axonia.communication.api.ChatChannelStatus;
import dev.axonia.communication.api.ChatRoomCatchUpPort;
import dev.axonia.communication.api.ChatSideState;
import dev.axonia.communication.api.CommunicationPort;
import dev.axonia.communication.api.MessageOutcomePort;
import dev.axonia.communication.api.MessageType;
import dev.axonia.communication.api.OutboundMessage;
import dev.axonia.communication.api.OutboxStatus;
import dev.axonia.communication.api.RoomCatchUp;
import dev.axonia.communication.api.SuppressionReason;
import dev.axonia.communication.api.spi.ChatDestinationsPort;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@CoreSpringBootTest
@ActiveProfiles("DEV")
@Sql(scripts = "/sql/cleanup.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_CLASS)
class ChatRoomCatchUpIntegrationTest {

    private static final String ORG = "org-room-catch-up";
    private static final URI URL = URI.create("https://hooks.slack.com/services/catch-up");
    private static final long ROOM = 41L;

    @Autowired
    private CommunicationPort communication;
    @Autowired
    private MessageOutcomePort outcomes;
    @Autowired
    private ChatRoomCatchUpPort catchUp;
    @Autowired
    private SweepUnit unit;
    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @MockitoBean
    private DeliveryGate gate;
    @MockitoBean
    private ChatDestinationsPort destinations;
    @MockitoBean
    private ChatTransport sender;

    @AfterEach
    void clear() {

        SecurityContextHolder.clearContext();
    }

    @Test
    void aRoomAddedAfterTheSend_receivesThePost() {

        var subject = "catch-up-added";
        withNoRoomsAtSendTime();
        enqueueAndDrain(subject);
        assertThat(signedInAs("leader-1", () -> outcomes.chatSideFor(MessageType.SESSION_WRAP_UP, subject)))
                .isEqualTo(ChatSideState.SETTLED);
        when(destinations.statusFor(ORG, ROOM)).thenReturn(new ChatChannelStatus.Ready(URL));
        when(gate.admit(any())).thenReturn(Optional.empty());

        var result = signedInAs("leader-1", () -> catchUp.sendToRoom(MessageType.SESSION_WRAP_UP, subject, ROOM));
        drain();

        assertThat(result).isEqualTo(RoomCatchUp.QUEUED);
        verify(destinations, atLeastOnce()).statusFor(ORG, ROOM);
        verify(sender, times(1)).post(URL, MessageType.SESSION_WRAP_UP, Map.of("sessionTitle", "Dojo"));
        var rooms = signedInAs("leader-1", () -> outcomes.roomOutcomesFor(MessageType.SESSION_WRAP_UP, subject));
        assertThat(rooms).singleElement().satisfies(room -> {
            assertThat(room.destinationId()).isEqualTo(ROOM);
            assertThat(room.status()).isEqualTo(OutboxStatus.SENT);
            assertThat(room.sentAt()).isNotNull();
        });
        assertThat(requestedBy(subject)).isEqualTo("leader-1");
        assertThat(signedInAs("leader-1", () -> catchUp.sendToRoom(MessageType.SESSION_WRAP_UP, subject, ROOM)))
                .isEqualTo(RoomCatchUp.ALREADY_SENT);
    }

    @Test
    void aRoomStillBroken_isStoppedAgain_andStaysOffered() {

        var subject = "catch-up-broken";
        withNoRoomsAtSendTime();
        enqueueAndDrain(subject);
        when(destinations.statusFor(ORG, ROOM)).thenReturn(new ChatChannelStatus.Broken());
        when(gate.admit(any())).thenReturn(Optional.of(SuppressionReason.DESTINATION_BROKEN));

        var first = signedInAs("leader-1", () -> catchUp.sendToRoom(MessageType.SESSION_WRAP_UP, subject, ROOM));
        drain();
        var second = signedInAs("leader-1", () -> catchUp.sendToRoom(MessageType.SESSION_WRAP_UP, subject, ROOM));

        assertThat(first).isEqualTo(RoomCatchUp.QUEUED);
        assertThat(second).isEqualTo(RoomCatchUp.QUEUED);
        verify(sender, never()).post(any(), any(), any());
        var rooms = signedInAs("leader-1", () -> outcomes.roomOutcomesFor(MessageType.SESSION_WRAP_UP, subject));
        assertThat(rooms).singleElement().satisfies(room -> {
            assertThat(room.status()).isEqualTo(OutboxStatus.PENDING);
            assertThat(room.reason()).isNull();
        });
        drain();
        rooms = signedInAs("leader-1", () -> outcomes.roomOutcomesFor(MessageType.SESSION_WRAP_UP, subject));
        assertThat(rooms).singleElement().satisfies(room -> {
            assertThat(room.status()).isEqualTo(OutboxStatus.SUPPRESSED);
            assertThat(room.reason()).isEqualTo(SuppressionReason.DESTINATION_BROKEN);
        });
    }

    @Test
    void organizationKillSwitchStoppedTheMessage_isNotOffered() {

        var subject = "catch-up-switch";
        when(destinations.channelTypes()).thenReturn(Set.of(MessageType.SESSION_WRAP_UP));
        when(gate.admit(any())).thenReturn(Optional.of(SuppressionReason.ORGANIZATION_OFF));
        enqueueAndDrain(subject);

        assertThat(signedInAs("leader-1", () -> outcomes.chatSideFor(MessageType.SESSION_WRAP_UP, subject)))
                .isEqualTo(ChatSideState.STOPPED);
        assertThat(signedInAs("leader-1", () -> catchUp.sendToRoom(MessageType.SESSION_WRAP_UP, subject, ROOM)))
                .isEqualTo(RoomCatchUp.NOT_OFFERED);
        verify(sender, never()).post(any(), any(), any());
    }

    private void withNoRoomsAtSendTime() {

        when(destinations.channelTypes()).thenReturn(Set.of(MessageType.SESSION_WRAP_UP));
        when(destinations.destinationsFor(anyString(), anyString())).thenReturn(List.of());
        when(gate.admit(any())).thenReturn(Optional.empty());
    }

    private void enqueueAndDrain(String subject) {

        signedInAs("leader-1", () -> communication.enqueue(message(subject)));
        drain();
    }

    private static OutboundMessage message(String subject) {

        return OutboundMessage.builder().type(MessageType.SESSION_WRAP_UP).subjectRef(subject)
                .recipientUserIds(List.of()).template("mail/session-wrap-up").facts(Map.of("sessionTitle", "Dojo"))
                .build();
    }

    private void drain() {

        OrganizationScope.runAs(ORG, () -> unit.drain(ORG, Instant.now().plus(Duration.ofMinutes(1))));
    }

    private String requestedBy(String subject) {

        return jdbc.queryForObject("""
                SELECT d.requested_by FROM communication_delivery d
                  JOIN communication_message m ON m.id = d.message_id
                 WHERE m.subject_ref = :subject AND m.organization_id = :org AND d.chat_destination_id = :room
                """, Map.of("subject", subject, "org", ORG, "room", ROOM), String.class);
    }

    private <T> T signedInAs(String userId, Supplier<T> action) {

        var jwt = Jwt.withTokenValue("token").header("alg", "none").subject(userId).claim("org", ORG).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        try {
            return action.get();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
