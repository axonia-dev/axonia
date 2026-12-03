package dev.axonia.events.domain;

import java.time.Instant;

/** A held session one person was recorded present at, named the way every surface names it. */
public record AttendedSession(Long sessionId, Long communityId, String title, Instant scheduledAt) {
}
