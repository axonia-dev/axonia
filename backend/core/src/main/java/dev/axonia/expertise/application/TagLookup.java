package dev.axonia.expertise.application;

import java.util.List;

public record TagLookup(List<String> matches, boolean exists) {

    public TagLookup {

        matches = List.copyOf(matches);
    }
}
