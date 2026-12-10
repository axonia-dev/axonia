package dev.axonia.events.adapter.out.persistence;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CoreJdbcTestSupport;
import dev.axonia.events.domain.AttendedSession;
import dev.axonia.events.domain.AttendedSessionsQuery;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcAudienceStoreTest extends CoreJdbcTestSupport {

    private static final Instant MAY = Instant.parse("2026-05-01T17:00:00Z");
    private static final Instant JUNE = Instant.parse("2026-06-01T17:00:00Z");

    @Autowired
    private AudienceRepository audienceRepository;

    @Autowired
    private SessionRepository sessionRepository;

    @Autowired
    private SeriesRepository seriesRepository;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private NamedParameterJdbcTemplate namedJdbc;

    private JdbcAudienceStore sut;

    private Long seriesId;

    @BeforeEach
    void seed() {

        jdbc.update("INSERT INTO community_kind (organization_id, label, created_at, updated_at, version) "
                + "VALUES ('default', 'Guild', now(), now(), 0) ON CONFLICT DO NOTHING");
        jdbc.update("INSERT INTO communities (id, organization_id, slug, name, kind_id, description, status, "
                + "created_at, updated_at, version) SELECT c.id,'default','c' || c.id,'C' || c.id, k.id,'','ACTIVE', "
                + "now(), now(), 0 FROM community_kind k, (VALUES (1), (2)) AS c(id) "
                + "WHERE k.organization_id='default' AND k.label='Guild' ON CONFLICT DO NOTHING");
        seriesId = seriesRepository.save(SeriesEntityMother.any().communityId(1L).title("Guild night").build()).getId();
        sut = new JdbcAudienceStore(audienceRepository, namedJdbc);
    }

    @Test
    void replace_keepsStayingRowsRemovesLeavingAndAddsArriving() {

        // given
        var sessionId = session(1L, "HELD", MAY, "Kafka night");
        sut.replace("default", sessionId, Set.of("alice", "bob"));
        var aliceId = jdbc.queryForObject("SELECT id FROM session_audience WHERE user_id = 'alice'", Long.class);

        // when
        sut.replace("default", sessionId, Set.of("alice", "carol"));

        // then
        assertThat(sut.userIds("default", sessionId)).containsExactly("alice", "carol");
        assertThat(audienceRepository.findAll()).filteredOn(row -> row.getUserId().equals("alice"))
                .extracting(AudienceEntity::getId).containsExactly(aliceId);
    }

    @Test
    void sizes_countsPeoplePerSession() {

        // given
        var may = session(1L, "HELD", MAY, "Kafka night");
        var june = session(1L, "HELD", JUNE, "Streams");
        var empty = session(1L, "HELD", JUNE.plusSeconds(2 * 86_400), "Nobody");
        sut.replace("default", may, Set.of("alice", "bob"));
        sut.replace("default", june, Set.of("alice"));

        // when
        var actual = sut.sizes("default", List.of(may, june, empty));

        // then
        assertThat(actual).containsOnly(Map.entry(may, 2), Map.entry(june, 1));
    }

    @Test
    void replace_toEmptyRemovesEveryone() {

        // given
        var sessionId = session(1L, "HELD", MAY, "Kafka night");
        sut.replace("default", sessionId, Set.of("alice"));

        // when
        sut.replace("default", sessionId, Set.of());

        // then
        assertThat(sut.userIds("default", sessionId)).isEmpty();
    }

    @Test
    void attended_listsOnlyTheCallersHeldSessionsNewestFirst() {

        // given
        var may = session(1L, "HELD", MAY, "Kafka night");
        var june = session(1L, "HELD", JUNE, null);
        var otherCommunity = session(2L, "HELD", JUNE.plusSeconds(3600), "Elsewhere");
        var scheduled = session(1L, "SCHEDULED", JUNE.plusSeconds(2 * 86_400), "Not yet");
        var notMine = session(1L, "HELD", JUNE.plusSeconds(3 * 86_400), "Bob only");
        List.of(may, june, otherCommunity, scheduled).forEach(id -> sut.replace("default", id, Set.of("alice")));
        sut.replace("default", notMine, Set.of("bob"));
        var everywhere = AttendedSessionsQuery.builder().organizationId("default").userId("alice").offset(0).limit(10)
                .build();
        var inOne = everywhere.toBuilder().communityId(1L).build();

        // when
        var actual = sut.attended(everywhere);

        // then
        assertThat(actual).containsExactly(new AttendedSession(otherCommunity, 2L, "Elsewhere", JUNE.plusSeconds(3600)),
                new AttendedSession(june, 1L, "Guild night", JUNE), new AttendedSession(may, 1L, "Kafka night", MAY));
        assertThat(sut.countAttended(everywhere)).isEqualTo(3L);
        assertThat(sut.attended(inOne)).extracting(AttendedSession::sessionId).containsExactly(june, may);
        assertThat(sut.countAttended(inOne)).isEqualTo(2L);
        assertThat(sut.attended(everywhere.toBuilder().offset(1).limit(1).build()))
                .extracting(AttendedSession::sessionId).containsExactly(june);
    }

    @Test
    void readers_countThePresentersOfARecordedSessionAsPresent() {

        // given carol recorded at a session alice and carol present, with alice named after the audience was recorded,
        // alice presenting at a held session whose audience was never recorded, and an "alice" presenting at a
        // recorded session of another organization
        var recorded = session(1L, "HELD", MAY, "Kafka night");
        sut.replace("default", recorded, Set.of("carol"));
        recordAudience(recorded);
        presenter(recorded, "alice");
        presenter(recorded, "carol");
        var unrecorded = session(1L, "HELD", JUNE, "Streams");
        presenter(unrecorded, "alice");
        var elsewhere = sessionRepository.save(SessionEntityMother.any().organizationId("other").seriesId(null)
                .status("HELD").scheduledAt(JUNE).occurrenceDate(null).title("Elsewhere").build()).getId();
        recordAudience(elsewhere);
        presenter(elsewhere, "alice");
        var alice = AttendedSessionsQuery.builder().organizationId("default").userId("alice").offset(0).limit(10)
                .build();

        // when
        var people = sut.userIds("default", recorded);
        var sizes = sut.sizes("default", List.of(recorded, unrecorded, elsewhere));
        var attended = sut.attended(alice);

        // then
        assertThat(people).containsExactly("alice", "carol");
        assertThat(sizes).containsOnly(Map.entry(recorded, 2));
        assertThat(attended).extracting(AttendedSession::sessionId).containsExactly(recorded);
        assertThat(sut.countAttended(alice)).isEqualTo(1L);
        assertThat(sut.userIds("default", elsewhere)).isEmpty();
    }

    private void recordAudience(Long sessionId) {

        jdbc.update("UPDATE community_session SET guest_count = 0, audience_recorded_at = now() WHERE id = ?",
                sessionId);
    }

    private void presenter(Long sessionId, String userId) {

        jdbc.update("INSERT INTO event_section_type (organization_id, label, expects_presenter, created_at, "
                + "updated_at, version, icon, accent_color) VALUES ('default', 'Talks', true, now(), now(), 0, "
                + "'wrench', '#123456') ON CONFLICT DO NOTHING");
        var sectionId = jdbc.queryForObject("INSERT INTO event_section (session_id, position, section_type_id) "
                + "SELECT ?, count(*), (SELECT min(id) FROM event_section_type) FROM event_section "
                + "WHERE session_id = ? RETURNING id", Long.class, sessionId, sessionId);
        var slotId = jdbc.queryForObject(
                "INSERT INTO event_slot (section_id, position, duration_minutes) VALUES (?, 0, 15) RETURNING id",
                Long.class, sectionId);
        jdbc.update("INSERT INTO event_slot_presenter (slot_id, user_id) VALUES (?, ?)", slotId, userId);
    }

    private Long session(long communityId, String status, Instant at, String title) {

        return sessionRepository.save(SessionEntityMother.any().seriesId(communityId == 1L ? seriesId : null)
                .communityId(communityId).status(status).scheduledAt(at)
                .occurrenceDate(communityId == 1L ? LocalDate.ofInstant(at, ZoneOffset.UTC) : null).title(title)
                .build()).getId();
    }
}
