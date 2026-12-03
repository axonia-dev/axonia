package dev.axonia.events.application;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/** The whole audience of a held session as one write: the people present, by user id, and the guests nobody matched. */
public record AudienceRequest(@NotNull List<@NotBlank String> people, @NotNull @PositiveOrZero Integer guests) {

    public AudienceRequest {
        people = people == null ? null : List.copyOf(people);
    }
}
