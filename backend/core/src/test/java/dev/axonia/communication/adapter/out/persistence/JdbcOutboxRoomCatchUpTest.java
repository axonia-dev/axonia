package dev.axonia.communication.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.transaction.BeforeTransaction;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.communication.api.ChatSideState;
import dev.axonia.communication.api.MessageType;
import dev.axonia.communication.api.OutboundMessage;
import dev.axonia.communication.api.OutboxStatus;
import dev.axonia.communication.api.SuppressionReason;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcOutboxRoomCatchUpTest extends CommunicationJdbcTestSupport {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final long ROOM = 7L;

    @Autowired
    private JdbcOutbox outbox;
    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @BeforeTransaction
    void authenticate() {

        authenticateAs("acme");
    }

    @AfterEach
    void clearSecurityContext() {

        SecurityContextHolder.clearContext();
    }

    private static void authenticateAs(String organization) {

        var jwt = Jwt.withTokenValue("token").header("alg", "none").subject("alice-sub").claim("org", organization)
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @Test
    void armRoom_insertsAPendingRowForARoomWithNone() {

        var messageId = enqueueMessage("rc-1");

        var armed = outbox.armRoom(messageId, ROOM, "leader-1", NOW);

        assertThat(armed).isTrue();
        var row = roomRow(messageId, ROOM);
        assertThat(row).containsEntry("channel", "CHAT").containsEntry("status", "PENDING").containsEntry("attempts", 0)
                .containsEntry("requested_by", "leader-1");
    }

    @Test
    void armRoom_rearmsADestinationBrokenRow() {

        var messageId = enqueueMessage("rc-2");
        seedRoomRow(messageId, "SUPPRESSED", "DESTINATION_BROKEN", 0);

        var armed = outbox.armRoom(messageId, ROOM, "leader-2", NOW);

        assertThat(armed).isTrue();
        assertThat(roomRow(messageId, ROOM)).containsEntry("status", "PENDING").containsEntry("attempts", 0)
                .containsEntry("requested_by", "leader-2").containsEntry("suppressed_reason", null);
    }

    @Test
    void armRoom_rearmsAnAbandonedRow() {

        var messageId = enqueueMessage("rc-3");
        seedRoomRow(messageId, "ABANDONED", null, 5);

        var armed = outbox.armRoom(messageId, ROOM, "leader-3", NOW);

        assertThat(armed).isTrue();
        assertThat(roomRow(messageId, ROOM)).containsEntry("status", "PENDING").containsEntry("attempts", 0)
                .containsEntry("suppressed_reason", null).containsEntry("requested_by", "leader-3");
    }

    @Test
    void armRoom_leavesSentPendingSendingAndFailedRowsAlone() {

        var messageId = enqueueMessage("rc-4");
        for (var status : List.of("SENT", "PENDING", "SENDING", "FAILED")) {
            jdbc.update("DELETE FROM communication_delivery WHERE message_id = :m AND chat_destination_id = :d",
                    Map.of("m", messageId, "d", ROOM));
            seedRoomRow(messageId, status, null, 2);

            var armed = outbox.armRoom(messageId, ROOM, "leader-4", NOW);

            assertThat(armed).as(status).isFalse();
            assertThat(roomRow(messageId, ROOM)).as(status).containsEntry("status", status).containsEntry("attempts", 2)
                    .containsEntry("requested_by", null);
        }
    }

    @Test
    void armRoom_leavesOtherSuppressionsAlone() {

        var messageId = enqueueMessage("rc-5");
        seedRoomRow(messageId, "SUPPRESSED", "ORGANIZATION_OFF", 0);

        assertThat(outbox.armRoom(messageId, ROOM, "leader-5", NOW)).isFalse();
        assertThat(roomRow(messageId, ROOM)).containsEntry("suppressed_reason", "ORGANIZATION_OFF");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void armRoom_twiceConcurrently_writesOneRow() throws Exception {

        authenticateAs("acme");
        var messageId = enqueueMessage("rc-6");
        var barrier = new CountDownLatch(1);
        Callable<Boolean> arm = () -> {
            authenticateAs("acme");
            barrier.await();
            return outbox.armRoom(messageId, ROOM, "leader-6", NOW);
        };
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(arm);
            var second = executor.submit(arm);
            barrier.countDown();

            var results = List.of(first.get(), second.get());

            assertThat(results).containsExactlyInAnyOrder(true, false);
            assertThat(outbox.roomRowsOf(messageId)).hasSize(1);
        } finally {
            executor.shutdownNow();
            jdbc.update("DELETE FROM communication_delivery WHERE message_id = :m", Map.of("m", messageId));
            jdbc.update("DELETE FROM communication_message WHERE id = :m", Map.of("m", messageId));
        }
    }

    @Test
    void chatSideOf_readsThePlaceholder() {

        var messageId = enqueueMessage("rc-7");
        jdbc.update("""
                UPDATE communication_delivery SET status = 'SUPPRESSED', suppressed_reason = 'EXPANDED'
                 WHERE message_id = :m AND chat_destination_id IS NULL
                """, Map.of("m", messageId));

        var side = outbox.chatSideOf(messageId);

        assertThat(side).hasValueSatisfying(chat -> {
            assertThat(chat.status()).isEqualTo("SUPPRESSED");
            assertThat(chat.suppressedReason()).isEqualTo("EXPANDED");
        });
    }

    @Test
    void chatSideOf_isEmptyWithoutAPlaceholder() {

        assertThat(outbox.chatSideOf(-1L)).isEmpty();
    }

    @Test
    void roomRowsOf_excludesThePlaceholder() {

        var messageId = enqueueMessage("rc-8");
        seedRoomRow(messageId, "SENT", null, 1);

        var rows = outbox.roomRowsOf(messageId);

        assertThat(rows).hasSize(1);
        var row = rows.getFirst();
        assertThat(row.destinationId()).isEqualTo(ROOM);
        assertThat(row.status()).isEqualTo("SENT");
        assertThat(row.suppressedReason()).isNull();
        assertThat(row.sentAt()).isEqualTo(NOW.truncatedTo(ChronoUnit.MILLIS));
    }

    @Test
    void armRoom_inAnotherOrganization_writesNothing() {

        var foreignMessage = jdbc.queryForObject("""
                INSERT INTO communication_message
                    (organization_id, message_type, subject_ref, template, facts, created_at, updated_at, version)
                VALUES ('other-org', 'session_wrap_up', 'rc-9', 't', '{}'::jsonb, now(), now(), 0) RETURNING id
                """, new MapSqlParameterSource(), Long.class);

        var armed = outbox.armRoom(foreignMessage, ROOM, "leader-9", NOW);

        assertThat(armed).isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM communication_delivery WHERE message_id = :m",
                Map.of("m", foreignMessage), Long.class)).isZero();
    }

    @Test
    void roomOutcomesFor_mapsRowsAndIsEmptyWithoutAMessage() {

        var messageId = enqueueMessage("rc-10");
        seedRoomRow(messageId, "SUPPRESSED", "DESTINATION_BROKEN", 0);

        var rooms = outbox.roomOutcomesFor(MessageType.SESSION_WRAP_UP, "rc-10");

        assertThat(rooms).singleElement().satisfies(room -> {
            assertThat(room.destinationId()).isEqualTo(ROOM);
            assertThat(room.status()).isEqualTo(OutboxStatus.SUPPRESSED);
            assertThat(room.reason()).isEqualTo(SuppressionReason.DESTINATION_BROKEN);
        });
        assertThat(outbox.roomOutcomesFor(MessageType.SESSION_WRAP_UP, "rc-none")).isEmpty();
    }

    @Test
    void chatSideFor_readsEachCase() {

        assertThat(outbox.chatSideFor(MessageType.SESSION_WRAP_UP, "rc-none")).isEqualTo(ChatSideState.NONE);
        var messageId = enqueueMessage("rc-11");
        assertThat(outbox.chatSideFor(MessageType.SESSION_WRAP_UP, "rc-11")).isEqualTo(ChatSideState.PENDING);
        jdbc.update("UPDATE communication_delivery SET status = 'SUPPRESSED', suppressed_reason = 'NO_DESTINATION' "
                + "WHERE message_id = :m", Map.of("m", messageId));
        assertThat(outbox.chatSideFor(MessageType.SESSION_WRAP_UP, "rc-11")).isEqualTo(ChatSideState.SETTLED);
        jdbc.update("DELETE FROM communication_delivery WHERE message_id = :m", Map.of("m", messageId));
        assertThat(outbox.chatSideFor(MessageType.SESSION_WRAP_UP, "rc-11")).isEqualTo(ChatSideState.STOPPED);
    }

    private long enqueueMessage(String subject) {

        whenChannelTypesAre(Set.of(MessageType.SESSION_WRAP_UP));
        outbox.enqueue(OutboundMessage.builder().type(MessageType.SESSION_WRAP_UP).subjectRef(subject)
                .recipientUserIds(List.of()).template("mail/session-wrap-up").facts(Map.of("sessionTitle", "Dojo"))
                .build());
        return outbox.findMessageForSubject(MessageType.SESSION_WRAP_UP, subject).orElseThrow().getId();
    }

    private void seedRoomRow(long messageId, String status, String reason, int attempts) {

        jdbc.update("""
                INSERT INTO communication_delivery
                    (organization_id, message_id, user_id, channel, chat_destination_id, status, suppressed_reason,
                     attempts, sent_at, created_at, updated_at, version)
                VALUES ('acme', :m, NULL, 'CHAT', :d, :status, :reason, :attempts, :now, :now, :now, 0)
                """, new MapSqlParameterSource().addValue("m", messageId).addValue("d", ROOM).addValue("status", status)
                .addValue("reason", reason).addValue("attempts", attempts).addValue("now", Timestamp.from(NOW)));
    }

    private Map<String, Object> roomRow(long messageId, long destination) {

        return jdbc.queryForMap("""
                SELECT channel, status, attempts, suppressed_reason, requested_by
                  FROM communication_delivery
                 WHERE message_id = :m AND chat_destination_id = :d
                """, Map.of("m", messageId, "d", destination));
    }
}
