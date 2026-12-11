package dev.axonia.communication.adapter.out.chat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.axonia.communication.adapter.out.chat.ChatPost.Item;
import dev.axonia.communication.adapter.out.chat.ChatPost.Link;
import dev.axonia.communication.adapter.out.chat.ChatPost.Section;
import dev.axonia.communication.application.note.FormattedNote;
import dev.axonia.communication.application.note.NoteParser;

import static org.assertj.core.api.Assertions.assertThat;

class SlackPlatformTest {

    private static final Link WRAP_UP = new Link("View the wrap-up", "https://axonia.example/s/1");

    private final SlackPlatform sut = new SlackPlatform();

    private static ChatPost.ChatPostBuilder wrapUp() {

        return ChatPost.builder().sender("Backend Guild").headline("Event sourcing")
                .whenLine("Held 1 September 2026 at 16:00").facts(Map.of("Attended", "24")).action(WRAP_UP);
    }

    private static ChatPost post(String headline, String body) {

        return wrapUp().headline(headline).note(NoteParser.parse(body)).build();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> blocks(Map<String, Object> payload) {

        return (List<Map<String, Object>>) payload.get("blocks");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> buttons(Map<String, Object> payload) {

        var actions = blocks(payload).stream().filter(block -> "actions".equals(block.get("type"))).toList();
        assertThat(actions).hasSize(1);
        return (List<Map<String, Object>>) actions.get(0).get("elements");
    }

    @Test
    void payload_carriesAFallbackTextBesideTheBlocks() {

        var payload = sut.payload(post("Event sourcing", "We agreed to spike it."));

        assertThat(payload.get("text")).isEqualTo("Backend Guild: Event sourcing");
        assertThat(payload).containsKey("blocks");
    }

    @Test
    void payload_withoutASecondaryActionCarriesOnlyThePrimaryButton() {

        var buttons = buttons(sut.payload(post("Event sourcing", null)));

        assertThat(buttons).hasSize(1);
        assertThat(buttons.get(0)).containsEntry("type", "button").containsEntry("style", "primary")
                .containsEntry("url", "https://axonia.example/s/1");
    }

    @Test
    void payload_offersTheSecondaryActionAsAPlainButtonAfterThePrimaryOne() {

        var buttons = buttons(sut
                .payload(wrapUp().secondaryAction(new Link("Watch the recording", "https://rec.example/1")).build()));

        assertThat(buttons).hasSize(2);
        assertThat(buttons.get(1)).isEqualTo(Map.of("type", "button", "url", "https://rec.example/1", "text",
                Map.of("type", "plain_text", "text", "Watch the recording")));
    }

    @Test
    void payload_listsEachSectionUnderItsHeadingWithLinksAndCaptions() {

        var talks = new Section("Talks", List.of(Item.builder().text("Event sourcing").caption("Ada").build(),
                Item.builder().text("Open floor").build()));
        var resources = new Section("Resources",
                List.of(Item.builder().text("Notes <v2>").url("https://axonia.example/a?b=1&c=2|x").build()));

        var payload = sut.payload(wrapUp().sections(List.of(talks, resources)).build());

        assertThat(blocks(payload)).contains(
                Map.of("type", "section", "text",
                        Map.of("type", "mrkdwn", "text", "*Talks*\n• Event sourcing, _Ada_\n• Open floor")),
                Map.of("type", "section", "text", Map.of("type", "mrkdwn", "text",
                        "*Resources*\n• <https://axonia.example/a?b=1&amp;c=2%7Cx|Notes &lt;v2&gt;>")));
    }

    @Test
    void payload_statesTheFactsAsSectionFields() {

        var payload = sut.payload(wrapUp().facts(Map.of("How was it?", "Open until 13 Nov")).build());

        assertThat(blocks(payload)).contains(Map.of("type", "section", "fields",
                List.of(Map.of("type", "mrkdwn", "text", "*How was it?*\nOpen until 13 Nov"))));
    }

    @Test
    void payload_sendsNoFieldsBlockWhenThereAreNoFacts() {

        var payload = sut.payload(wrapUp().facts(Map.of()).build());

        assertThat(blocks(payload)).noneMatch(block -> block.containsKey("fields"));
    }

    @Test
    void payload_escapesMemberTypedTextSoATitleCannotRenderAsALink() {

        var payload = sut.payload(post("<https://evil.test|Click here>", "a & b <c>"));

        assertThat(payload.toString()).doesNotContain("<https://evil.test|");
        assertThat(payload.toString()).contains("&lt;https://evil.test|Click here&gt;");
        assertThat(payload.toString()).contains("a &amp; b &lt;c&gt;");
    }

    @Test
    void payload_omitsTheSenderLineAndTheWhenContextRatherThanEmptyOnes() {

        var post = ChatPost.builder().headline("Event sourcing").action(WRAP_UP).build();

        var payload = sut.payload(post);

        assertThat(payload.get("text")).isEqualTo("Event sourcing");
        assertThat(blocks(payload)).noneMatch(block -> "context".equals(block.get("type")));
        @SuppressWarnings("unchecked")
        var headerText = (Map<String, Object>) blocks(payload).get(0).get("text");
        assertThat(headerText.get("text")).isEqualTo("Event sourcing");
    }

    @Test
    void payload_sendsNoNoteBlockForANoteWithoutVisibleText() {

        var invisible = new FormattedNote(List.of(new FormattedNote.Paragraph(List.of(new FormattedNote.LineBreak()))));

        assertThat(sut.payload(wrapUp().note(invisible).build())).isEqualTo(sut.payload(post("Event sourcing", null)));
    }
}
