package dev.axonia.communication.adapter.out.chat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.axonia.communication.application.note.FormattedNote;
import lombok.Builder;

/**
 * What a post says, before any platform has decided how it looks. One builder per message type fills this in, and one
 * mapper per platform turns it into that product's JSON, so "what a wrap-up says in chat" is decided once rather than
 * once per platform.
 *
 * <p>
 * {@code facts} is ordered, because a reader scanning a card reads it in the order it was written. A section with no
 * items is dropped, so no platform renders a heading over nothing.
 */
@Builder
public record ChatPost(String sender, String headline, String whenLine, FormattedNote note, List<Section> sections,
        Map<String, String> facts, Link action, Link secondaryAction) {

    public static final int MAX_NOTE_LENGTH = 2900;

    public ChatPost {
        note = note == null || note.isEmpty() ? null : note;
        sections = sections == null
                ? List.of()
                : sections.stream().filter(section -> !section.items().isEmpty()).toList();
        facts = facts == null ? Map.of() : new LinkedHashMap<>(facts);
    }

    public record Section(String heading, List<Item> items) {

        public Section {
            items = List.copyOf(items);
        }
    }

    /** One line of a section: {@code caption} is the quieter line beneath it, {@code url} makes the text a link. */
    @Builder
    public record Item(String text, String caption, String url) {
    }

    public record Link(String label, String url) {
    }
}
