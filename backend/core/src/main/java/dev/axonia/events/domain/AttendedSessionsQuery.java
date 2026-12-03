package dev.axonia.events.domain;

import lombok.Builder;

/** Whose attended sessions to page through, in one community or, with no community, across the Organization. */
@Builder(toBuilder = true)
public record AttendedSessionsQuery(String organizationId, String userId, Long communityId, int offset, int limit) {
}
