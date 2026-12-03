package dev.axonia.events.application;

import java.time.Instant;

/** One held session the caller was recorded present at, for their own record of what they attended. */
public record AttendedSessionView(Long sessionId, String communitySlug, String communityName, String title,
        Instant scheduledAt) {
}
