package dev.axonia.events.api;

import java.util.List;

import lombok.Builder;

/**
 * Who was present at a held session, as far as the caller may know it. {@code attendedCount} (people plus guests) is
 * there for every reader once the audience is recorded; {@code people} and {@code guests} only for a caller allowed to
 * see the named audience, and null for everyone else, never filtered by the client.
 */
@Builder
public record SessionAudience(boolean recorded, Integer attendedCount, boolean selfAttended,
        List<AudiencePerson> people, Integer guests) {

    public static final SessionAudience NOT_RECORDED = new SessionAudience(false, null, false, null, null);

    public SessionAudience {
        people = people == null ? null : List.copyOf(people);
    }
}
