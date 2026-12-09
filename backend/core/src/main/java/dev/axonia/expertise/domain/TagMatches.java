package dev.axonia.expertise.domain;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

public final class TagMatches {

    private TagMatches() {
    }

    public static List<String> matching(Collection<String> names, String normalizedQuery, int limit) {

        var prefixed = names.stream().filter(name -> name.startsWith(normalizedQuery)).sorted();
        var containing = names.stream()
                .filter(name -> name.contains(normalizedQuery) && !name.startsWith(normalizedQuery)).sorted();
        return Stream.concat(prefixed, containing).limit(limit).toList();
    }
}
