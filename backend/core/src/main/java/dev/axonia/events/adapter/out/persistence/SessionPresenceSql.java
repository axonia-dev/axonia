package dev.axonia.events.adapter.out.persistence;

/**
 * Who was present at a session, stated in SQL for every query that reads an audience: the people recorded, and once an
 * audience is recorded, the session's presenters, who are present by definition even when the agenda named them after
 * the audience was recorded.
 *
 * <p>
 * {@link #PRESENT} is a derived table with the columns {@code organization_id}, {@code session_id} and {@code user_id},
 * one row per person present; alias it where it is used.
 */
public final class SessionPresenceSql {

    public static final String PRESENT = """
            (
                SELECT organization_id, session_id, user_id FROM session_audience
                UNION
                SELECT presence_cs.organization_id, presence_cs.id, presence_sp.user_id
                FROM community_session presence_cs
                JOIN event_section presence_sec ON presence_sec.session_id = presence_cs.id
                JOIN event_slot presence_sl ON presence_sl.section_id = presence_sec.id
                JOIN event_slot_presenter presence_sp ON presence_sp.slot_id = presence_sl.id
                WHERE presence_cs.audience_recorded_at IS NOT NULL
            )""";

    private SessionPresenceSql() {
    }
}
