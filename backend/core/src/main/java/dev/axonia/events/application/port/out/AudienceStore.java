package dev.axonia.events.application.port.out;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.axonia.events.domain.AttendedSession;
import dev.axonia.events.domain.AttendedSessionsQuery;

public interface AudienceStore {

    List<String> userIds(String organizationId, Long sessionId);

    /** How many people each recorded session's audience holds, keyed by session id; a session with none is absent. */
    Map<Long, Integer> sizes(String organizationId, Collection<Long> sessionIds);

    /** Makes the session's audience exactly {@code userIds}, keeping the rows of people already in it. */
    void replace(String organizationId, Long sessionId, Set<String> userIds);

    List<AttendedSession> attended(AttendedSessionsQuery query);

    long countAttended(AttendedSessionsQuery query);
}
