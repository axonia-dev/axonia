package dev.axonia.events.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.events.application.port.out.AudienceStore;
import dev.axonia.events.domain.AttendedSession;
import dev.axonia.events.domain.AttendedSessionsQuery;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class JdbcAudienceStore implements AudienceStore {

    private static final String ATTENDED_JOIN = """
            FROM {present} a
            JOIN community_session cs ON cs.id = a.session_id AND cs.organization_id = a.organization_id
            """.replace("{present}", SessionPresenceSql.PRESENT);

    private static final String ATTENDED_WHERE = """
            WHERE a.organization_id = :org AND a.user_id = :user AND cs.status = 'HELD'
              AND (CAST(:community AS bigint) IS NULL OR cs.community_id = :community)
            """;

    private static final String ATTENDED_SQL = "SELECT cs.id, cs.community_id, cs.scheduled_at, COALESCE("
            + SessionNameSql.NAME + ", 'Session') AS title\n" + ATTENDED_JOIN + SessionNameSql.SOURCES + ATTENDED_WHERE
            + "ORDER BY cs.scheduled_at DESC, cs.id DESC LIMIT :limit OFFSET :offset";

    private static final String COUNT_SQL = "SELECT count(*) " + ATTENDED_JOIN + ATTENDED_WHERE;

    private static final String PEOPLE_SQL = "SELECT user_id FROM " + SessionPresenceSql.PRESENT
            + " a WHERE organization_id = :org AND session_id = :session ORDER BY user_id";

    private static final String SIZES_SQL = "SELECT session_id, count(*) AS people FROM " + SessionPresenceSql.PRESENT
            + " a WHERE organization_id = :org AND session_id IN (:ids) GROUP BY session_id";

    private final AudienceRepository audienceRepository;
    private final NamedParameterJdbcTemplate jdbc;

    @Override
    @Transactional(readOnly = true)
    public List<String> userIds(String organizationId, Long sessionId) {

        return jdbc.queryForList(PEOPLE_SQL,
                new MapSqlParameterSource("org", organizationId).addValue("session", sessionId), String.class);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Integer> sizes(String organizationId, Collection<Long> sessionIds) {

        var sizes = new HashMap<Long, Integer>();
        jdbc.query(SIZES_SQL, new MapSqlParameterSource("org", organizationId).addValue("ids", sessionIds), rs -> {
            sizes.put(rs.getLong("session_id"), rs.getInt("people"));
        });
        return sizes;
    }

    @Override
    @Transactional
    public void replace(String organizationId, Long sessionId, Set<String> userIds) {

        var stored = new HashSet<>(audienceRepository.findUserIds(organizationId, sessionId));
        var leaving = stored.stream().filter(id -> !userIds.contains(id)).toList();
        if (!leaving.isEmpty()) {
            audienceRepository.deleteUserIds(organizationId, sessionId, leaving);
        }
        var arriving = userIds.stream().filter(id -> !stored.contains(id)).sorted().map(
                id -> AudienceEntity.builder().organizationId(organizationId).sessionId(sessionId).userId(id).build())
                .toList();
        audienceRepository.saveAll(arriving);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AttendedSession> attended(AttendedSessionsQuery query) {

        return jdbc.query(ATTENDED_SQL,
                params(query).addValue("limit", query.limit()).addValue("offset", query.offset()),
                JdbcAudienceStore::mapAttended);
    }

    @Override
    @Transactional(readOnly = true)
    public long countAttended(AttendedSessionsQuery query) {

        var count = jdbc.queryForObject(COUNT_SQL, params(query), Long.class);
        return count == null ? 0 : count;
    }

    private static MapSqlParameterSource params(AttendedSessionsQuery query) {

        return new MapSqlParameterSource("org", query.organizationId()).addValue("user", query.userId())
                .addValue("community", query.communityId());
    }

    private static AttendedSession mapAttended(ResultSet rs, int rowNum) throws SQLException {

        return new AttendedSession(rs.getLong("id"), rs.getLong("community_id"), rs.getString("title"),
                rs.getTimestamp("scheduled_at").toInstant());
    }
}
