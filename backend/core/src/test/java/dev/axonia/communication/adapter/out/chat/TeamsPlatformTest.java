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

class TeamsPlatformTest {

    private static final Link WRAP_UP = new Link("View the wrap-up", "https://axonia.example/s/1");

    private final TeamsPlatform sut = new TeamsPlatform();

    private static ChatPost.ChatPostBuilder wrapUp() {

        return ChatPost.builder().sender("Backend Guild").headline("Event sourcing")
                .whenLine("Held 1 September 2026 at 16:00").facts(Map.of("Attended", "24")).action(WRAP_UP);
    }

    private static ChatPost post(String headline, String body) {

        return wrapUp().headline(headline).note(NoteParser.parse(body)).build();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> card(Map<String, Object> payload) {

        var attachments = (List<Map<String, Object>>) payload.get("attachments");
        return (Map<String, Object>) attachments.get(0).get("content");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> body(Map<String, Object> payload) {

        return (List<Map<String, Object>>) card(payload).get("body");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> actions(Map<String, Object> payload) {

        return (List<Map<String, Object>>) card(payload).get("actions");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> itemLines(Map<String, Object> columnSet) {

        var columns = (List<Map<String, Object>>) columnSet.get("columns");
        return (List<Map<String, Object>>) columns.get(1).get("items");
    }

    @Test
    void payload_isAFullWidthAdaptiveCardAttachment() {

        var payload = sut.payload(post("Event sourcing", null));

        assertThat(payload.get("type")).isEqualTo("message");
        @SuppressWarnings("unchecked")
        var attachments = (List<Map<String, Object>>) payload.get("attachments");
        assertThat(attachments).hasSize(1);
        assertThat(attachments.get(0).get("contentType")).isEqualTo("application/vnd.microsoft.card.adaptive");
        assertThat(card(payload)).containsEntry("type", "AdaptiveCard").containsEntry("msteams",
                Map.of("width", "Full"));
    }

    @Test
    void payload_leadsWithTheHeadlineAndQuietsTheSenderAndTheWhenLine() {

        var body = body(sut.payload(post("Event sourcing", null)));

        assertThat(body.get(0)).containsEntry("text", "Backend Guild").containsEntry("isSubtle", true)
                .containsEntry("size", "Small");
        assertThat(body.get(1)).containsEntry("text", "Event sourcing").containsEntry("size", "Large")
                .containsEntry("weight", "Bolder");
        assertThat(body.get(2)).containsEntry("text", "Held 1 September 2026 at 16:00").containsEntry("isSubtle", true);
    }

    @Test
    void payload_withoutASecondaryActionCarriesOnlyThePrimaryOne() {

        var actions = actions(sut.payload(post("Event sourcing", null)));

        assertThat(actions).containsExactly(Map.of("type", "Action.OpenUrl", "title", "View the wrap-up", "url",
                "https://axonia.example/s/1", "style", "positive"));
    }

    @Test
    void payload_offersTheSecondaryActionAsAPlainButtonAfterThePrimaryOne() {

        var recording = "https://rec.example/meetingrecap?driveId=b%21x_y";
        var actions = actions(
                sut.payload(wrapUp().secondaryAction(new Link("Watch the recording", recording)).build()));

        assertThat(actions).hasSize(2);
        assertThat(actions.get(0)).containsEntry("style", "positive");
        assertThat(actions.get(1))
                .isEqualTo(Map.of("type", "Action.OpenUrl", "title", "Watch the recording", "url", recording));
    }

    @Test
    void payload_rendersEachItemAsABulletWithItsCaptionQuietBeneath() {

        var talks = new Section("Talks", List.of(Item.builder().text("Event sourcing").caption("Ada Lovelace").build(),
                Item.builder().text("Open floor").build()));

        var body = body(sut.payload(wrapUp().sections(List.of(talks)).build()));

        var heading = body.stream().filter(block -> "Talks".equals(block.get("text"))).findFirst().orElseThrow();
        assertThat(heading).containsEntry("weight", "Bolder");
        var bullets = body.stream().filter(block -> "ColumnSet".equals(block.get("type"))).toList();
        assertThat(bullets).hasSize(2);
        assertThat(itemLines(bullets.get(0))).hasSize(2);
        assertThat(itemLines(bullets.get(0)).get(0)).containsEntry("text", "Event sourcing");
        assertThat(itemLines(bullets.get(0)).get(1)).containsEntry("text", "Ada Lovelace")
                .containsEntry("isSubtle", true).containsEntry("spacing", "None");
        assertThat(itemLines(bullets.get(1))).hasSize(1);
    }

    @Test
    void payload_linksAnItemWithAnUnescapedUrlAndAnEscapedLabel() {

        var resources = new Section("Resources",
                List.of(Item.builder().text("Notes_v2 [draft]").url("https://axonia.example/a_b (1)").build()));

        var body = body(sut.payload(wrapUp().sections(List.of(resources)).build()));

        var bullet = body.stream().filter(block -> "ColumnSet".equals(block.get("type"))).findFirst().orElseThrow();
        assertThat(itemLines(bullet).get(0)).containsEntry("text",
                "[Notes\\_v2 \\[draft\\]](https://axonia.example/a_b%20%281%29)");
    }

    @Test
    void payload_statesTheFactsAsAFactSet() {

        var body = body(sut.payload(wrapUp().facts(Map.of("How was it?", "Open until 13 Nov")).build()));

        assertThat(body).contains(Map.of("type", "FactSet", "spacing", "Medium", "facts",
                List.of(Map.of("title", "How was it?", "value", "Open until 13 Nov"))));
    }

    @Test
    void payload_sendsNoFactSetWhenThereAreNoFacts() {

        var body = body(sut.payload(wrapUp().facts(Map.of()).build()));

        assertThat(body).noneMatch(block -> "FactSet".equals(block.get("type")));
    }

    @Test
    void payload_escapesTheMarkdownAdaptiveCardsDoRender() {

        var payload = sut.payload(post("**not bold**", "[label](javascript:alert(1)) `code`"));

        assertThat(payload.toString()).doesNotContain("](javascript").contains("\\*\\*not bold\\*\\*")
                .contains("label \\`code\\`");
    }

    @Test
    void payload_escapesTheBackslashFirstSoAPriorEscapeCannotReviveALink() {

        var payload = sut.payload(post("Event sourcing", "\\[Click here\\] and \\\\"));

        assertThat(payload.toString()).contains("\\[Click here\\] and \\\\");
    }

    @Test
    void payload_omitsTheSenderAndWhenBlocksRatherThanEmptyLines() {

        var post = ChatPost.builder().headline("Event sourcing").action(WRAP_UP).build();

        var body = body(sut.payload(post));

        assertThat(body).hasSize(1);
        assertThat(body.get(0)).containsEntry("text", "Event sourcing");
    }

    @Test
    void payload_sendsNoNoteBlockForANoteWithoutVisibleText() {

        var invisible = new FormattedNote(List.of(new FormattedNote.Paragraph(List.of(new FormattedNote.LineBreak()))));

        assertThat(sut.payload(wrapUp().note(invisible).build())).isEqualTo(sut.payload(post("Event sourcing", null)));
    }
}
