package dev.axonia.communication.adapter.out.chat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

import org.springframework.stereotype.Component;

import dev.axonia.communication.adapter.out.chat.ChatPost.Item;
import dev.axonia.communication.adapter.out.chat.ChatPost.Link;
import dev.axonia.communication.adapter.out.chat.ChatPost.Section;
import dev.axonia.communication.api.MessageType;
import dev.axonia.communication.application.FactStrings;
import dev.axonia.communication.application.note.FormattedNote;
import dev.axonia.communication.application.note.NoteParser;

/**
 * Turns one message's frozen facts into a {@link ChatPost}. Reads exactly the keys {@code events}' {@code SessionFacts}
 * writes - not linkable from here, since {@code communication} never depends on {@code events} - and drops an absent
 * fact rather than rendering an empty row for it.
 */
@Component
public class ChatPostBuilders {

    ChatPost build(MessageType type, Map<String, Object> facts) {

        if (MessageType.SESSION_UPCOMING.equals(type)) {
            return upcoming(facts);
        }
        if (MessageType.SESSION_WRAP_UP.equals(type)) {
            return wrapUp(facts);
        }
        // ChatDestinationsPort.channelTypes() claims only the two above, and JdbcOutbox writes a chat row for nothing
        // else; whoever widens channelTypes() adds the type here too.
        throw new IllegalArgumentException(type.code() + " does not post to a channel");
    }

    private ChatPost upcoming(Map<String, Object> facts) {

        var details = new LinkedHashMap<String, String>();
        putIfPresent(details, "Open slots", positiveCount(facts.get("openSlotCount")));
        return common(facts, "View the session").whenLine(FactStrings.when(facts, "Happening"))
                .sections(List.of(talks(facts))).facts(details).build();
    }

    private ChatPost wrapUp(Map<String, Object> facts) {

        var details = new LinkedHashMap<String, String>();
        putIfPresent(details, "Attended", positiveCount(facts.get("attendeeCount")));
        putIfPresent(details, "How was it?", feedbackLine(facts));
        return common(facts, "View the wrap-up").whenLine(FactStrings.when(facts, "Held")).note(noteOf(facts))
                .sections(List.of(talks(facts), resources(facts))).facts(details).secondaryAction(recording(facts))
                .build();
    }

    private static FormattedNote noteOf(Map<String, Object> facts) {

        var note = NoteParser.parse(FactStrings.text(facts.get("followUpNotes")));
        return note.isEmpty() ? null : note;
    }

    private ChatPost.ChatPostBuilder common(Map<String, Object> facts, String actionLabel) {

        return ChatPost.builder().sender(FactStrings.senderName(facts)).headline(FactStrings.headline(facts))
                .action(new Link(actionLabel, FactStrings.text(facts.get("sessionUrl"))));
    }

    /**
     * A talk whose presenter did not resolve renders its title alone, the same absent-state the mail templates already
     * use rather than leaking an unresolved id.
     */
    private static Section talks(Map<String, Object> facts) {

        return new Section("Talks", items(facts.get("talks"), talk -> {
            var title = FactStrings.text(talk.get("title"));
            return title == null
                    ? null
                    : Item.builder().text(title).caption(FactStrings.text(talk.get("presenter"))).build();
        }));
    }

    /**
     * Session-level only: {@code talks[].resources} stays out of the post by design, named in
     * {@code ChatPostMatchesMailTest}'s own deliberately-omitted set. Linked only for http(s), as the mail does.
     */
    private static Section resources(Map<String, Object> facts) {

        return new Section("Resources", items(facts.get("resources"), resource -> {
            var url = FactStrings.text(resource.get("url"));
            if (url == null) {
                return null;
            }
            var title = FactStrings.text(resource.get("title"));
            return Item.builder().text(title == null ? url : title).url(isWebAddress(url) ? url : null).build();
        }));
    }

    private static List<Item> items(Object value, Function<Map<?, ?>, Item> item) {

        if (!(value instanceof List<?> list)) {
            return List.of();
        }
        return list.stream().filter(Map.class::isInstance).<Map<?, ?>>map(Map.class::cast).map(item)
                .filter(Objects::nonNull).toList();
    }

    /** Offered only for an address the mail would also link, so the post never carries a button the mail drops. */
    private static Link recording(Map<String, Object> facts) {

        var url = FactStrings.text(facts.get("recordingUrl"));
        return url != null && isWebAddress(url) ? new Link("Watch the recording", url) : null;
    }

    private static boolean isWebAddress(String url) {

        return url.startsWith("https://") || url.startsWith("http://");
    }

    private static String feedbackLine(Map<String, Object> facts) {

        var closesOn = FactStrings.shortDay(facts, "feedbackClosesAt");
        return closesOn == null ? null : "Open until " + closesOn;
    }

    private static String positiveCount(Object value) {

        return value instanceof Number number && number.intValue() > 0 ? String.valueOf(number.intValue()) : null;
    }

    private static void putIfPresent(Map<String, String> details, String label, String value) {

        if (value != null) {
            details.put(label, value);
        }
    }
}
