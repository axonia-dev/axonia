package dev.axonia.events.api;

import java.util.List;
import java.util.Objects;

import lombok.Builder;

/**
 * An audience as an agent names it: each person by display name, email or user id, resolved the way a presenter is, and
 * the present people it could not name. A reference that resolves to nobody, or to more than one person, refuses the
 * whole write: an unmatched name is never stored, only counted among the guests by whoever retries.
 */
@Builder
public record AudienceReferences(List<String> people, Integer guests) {

    public AudienceReferences {
        people = people == null ? List.of() : List.copyOf(people.stream().filter(Objects::nonNull).toList());
    }
}
