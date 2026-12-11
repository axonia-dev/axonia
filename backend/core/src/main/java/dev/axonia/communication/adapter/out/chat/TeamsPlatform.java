package dev.axonia.communication.adapter.out.chat;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

import dev.axonia.communication.api.ChatPlatformName;

@Component
class TeamsPlatform implements ChatPlatform {

    private static final List<String> HOST_SUFFIXES = List.of(".environment.api.powerplatform.com", ".logic.azure.com",
            ".webhook.office.com");
    private static final String BULLET_WIDTH = "12px";

    @Override
    public ChatPlatformName name() {

        return ChatPlatformName.TEAMS;
    }

    /**
     * Every route a Teams webhook has taken. Power Automate moved its trigger endpoint from {@code *.logic.azure.com}
     * to {@code *.environment.api.powerplatform.com} and retired the old host for commercial tenants on 30 November
     * 2025, so a flow built today hands the leader something like
     * {@code https://<environment>.1f.environment.api.powerplatform.com:443/powerautomate/automations/direct/...}. The
     * segment ahead of {@code environment} varies by tenant and region, which is why this matches a suffix rather than
     * a fixed host. The legacy {@code *.logic.azure.com} URLs and the older Office 365 connector
     * ({@code *.webhook.office.com}) stay claimed: a destination configured before the move must keep working.
     *
     * <p>
     * The leading dot is load-bearing - a bare {@code endsWith} would also claim
     * {@code notlogic.azure.com.attacker.test}.
     *
     * <p>
     * Sovereign clouds are deliberately absent. Microsoft excluded them from that migration and publishes no host shape
     * this could be written against, and a guessed domain in an allowlist that decides whether a request leaves the
     * network is worse than a missing one: the missing one fails closed, with the message
     * {@code ChatDestinationService} names the platform in. Add one when a tenant on that cloud reports it, not before.
     */
    @Override
    public boolean claims(URI url) {

        var host = url.getHost() == null ? "" : url.getHost().toLowerCase(Locale.ROOT);
        return HOST_SUFFIXES.stream().anyMatch(host::endsWith);
    }

    /**
     * An Adaptive Card inside the {@code message} envelope both routes accept: a Power Automate "post a card" flow and
     * the legacy connector read the same shape, which is what lets one payload serve both without axonia knowing which
     * route the leader built.
     *
     * <p>
     * Adaptive Card {@code TextBlock} renders a restricted markdown, so member-typed text is escaped for the constructs
     * it honours - emphasis ({@code *}/{@code _}), inline code ({@code `}) and link brackets ({@code [}/{@code ]}) -
     * for the same reason Slack's is. The closing note is parsed first and rendered by {@link TeamsNote}, which writes
     * its own bold, italics, links and lists. A URL is never escaped: it goes into a link target, where a backslash
     * would break it.
     */
    @Override
    public Map<String, Object> payload(ChatPost post) {

        var body = new ArrayList<Map<String, Object>>();
        if (post.sender() != null) {
            body.add(textBlock(escape(post.sender()), Map.of("size", "Small", "weight", "Bolder", "isSubtle", true)));
        }
        body.add(textBlock(escape(post.headline()), Map.of("size", "Large", "weight", "Bolder", "spacing", "Small")));
        if (post.whenLine() != null) {
            body.add(textBlock(escape(post.whenLine()), Map.of("isSubtle", true, "spacing", "Small")));
        }
        if (post.note() != null) {
            body.add(textBlock(TeamsNote.of(post.note(), ChatPost.MAX_NOTE_LENGTH), Map.of("spacing", "Medium")));
        }
        post.sections().forEach(section -> {
            body.add(textBlock(escape(section.heading()), Map.of("weight", "Bolder", "spacing", "Medium")));
            section.items().forEach(item -> body.add(bulleted(item)));
        });
        if (!post.facts().isEmpty()) {
            body.add(Map.of("type", "FactSet", "spacing", "Medium", "facts", post.facts().entrySet().stream()
                    .map(fact -> Map.of("title", escape(fact.getKey()), "value", escape(fact.getValue()))).toList()));
        }
        var card = Map.of("type", "AdaptiveCard", "version", "1.4", "msteams", Map.of("width", "Full"), "body",
                List.copyOf(body), "actions", actions(post));
        return Map.of("type", "message", "attachments",
                List.of(Map.of("contentType", "application/vnd.microsoft.card.adaptive", "content", card)));
    }

    /** A bullet column beside the item, so a wrapped line and its caption stay aligned under the text. */
    private static Map<String, Object> bulleted(ChatPost.Item item) {

        var lines = new ArrayList<Map<String, Object>>();
        var text = escape(item.text());
        lines.add(textBlock(item.url() == null ? text : "[" + text + "](" + TeamsNote.url(item.url()) + ")", Map.of()));
        if (item.caption() != null) {
            lines.add(textBlock(escape(item.caption()), Map.of("size", "Small", "isSubtle", true, "spacing", "None")));
        }
        return Map.of("type", "ColumnSet", "spacing", "Small", "columns",
                List.of(Map.of("type", "Column", "width", BULLET_WIDTH, "items", List.of(textBlock("•", Map.of()))),
                        Map.of("type", "Column", "width", "stretch", "items", List.copyOf(lines))));
    }

    private static List<Map<String, Object>> actions(ChatPost post) {

        var actions = new ArrayList<Map<String, Object>>();
        actions.add(Map.of("type", "Action.OpenUrl", "title", post.action().label(), "url", post.action().url(),
                "style", "positive"));
        if (post.secondaryAction() != null) {
            actions.add(Map.of("type", "Action.OpenUrl", "title", post.secondaryAction().label(), "url",
                    post.secondaryAction().url()));
        }
        return List.copyOf(actions);
    }

    private static Map<String, Object> textBlock(String text, Map<String, Object> style) {

        var block = new LinkedHashMap<String, Object>();
        block.put("type", "TextBlock");
        block.put("text", text);
        block.put("wrap", true);
        block.putAll(style);
        return block;
    }

    /**
     * Escapes the markdown an Adaptive Card TextBlock actually honours, so member-typed text renders as typed. Order
     * matters: the backslash goes first, or a member's own backslash pairs up with one this method adds and unescapes
     * the character behind it - the same escaping-order rule Slack's own {@code escape} follows for the ampersand.
     * Typing {@code \[Click here\](https://evil.test)} in an attempt to defang their own brackets must not instead hand
     * the unescaped pair back to the renderer as a live link.
     */
    private static String escape(String raw) {

        return raw == null ? "" : TeamsNote.escape(raw);
    }
}
