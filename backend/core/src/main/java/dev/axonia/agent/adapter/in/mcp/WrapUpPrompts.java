package dev.axonia.agent.adapter.in.mcp;

import java.util.List;

import org.springframework.ai.mcp.annotation.McpArg;
import org.springframework.ai.mcp.annotation.McpPrompt;
import org.springframework.stereotype.Component;

import io.modelcontextprotocol.spec.McpSchema.GetPromptResult;
import io.modelcontextprotocol.spec.McpSchema.PromptMessage;
import io.modelcontextprotocol.spec.McpSchema.Role;
import io.modelcontextprotocol.spec.McpSchema.TextContent;

/**
 * The prompt an organizer runs to turn a session's transcript into the note of its wrap-up. It reads and writes nothing
 * itself, so it needs no scope: the agent saves the recap through the wrap-up tools, under theirs.
 */
@Component
class WrapUpPrompts {

    static final String RECAP_PROMPT = "session.recap";

    static final String RECAP_INSTRUCTIONS = """
            Write a recap of the takeaways of this session in Markdown.

            Format:
            - One short intro sentence with the headline (what matters most).
            - Then 3 to 5 bullets, each starting with a bold label, followed by one short sentence.
            - One final line for the single most important action or reminder.

            Rules:
            - It must fit in a small recap box: roughly 80 words max.
            - Output must be in Markdown format (for copy paste).
            - Only outcomes, decisions, and actions. No background, no explanations, no who-said-what.
            - Plain dash only, never the em dash.
            - No headings, no tables, no action item lists.
            - Output the recap inline in chat, do not save a file.
            """;

    @McpPrompt(name = RECAP_PROMPT, description = "Write the recap of a session from its transcript: a headline, 3 to "
            + "5 labelled takeaways and one action, in about 80 words of Markdown. Give a session id to be offered to "
            + "save it as that session's note.")
    public GetPromptResult recap(
            @McpArg(name = "transcript", description = "The session's transcript", required = true) String transcript,
            @McpArg(name = "sessionId", description = "Optional id of the session the recap is for", required = false) String sessionId) {

        var text = RECAP_INSTRUCTIONS + saving(sessionId) + "\nTranscript:\n<transcript>\n" + transcript
                + "\n</transcript>\n";
        return GetPromptResult.builder(List.of(new PromptMessage(Role.USER, new TextContent(text))))
                .description("Session recap").build();
    }

    private static String saving(String sessionId) {

        if (sessionId == null || sessionId.isBlank()) {
            return "";
        }
        return "\nThen offer to save the recap as the note of session " + sessionId.strip() + ", and save it only "
                + "once the user agrees: read the session with session.get, then save it with "
                + WrapUpTools.UPDATE_TOOL + " if it is HELD, otherwise with " + WrapUpTools.CLOSE_TOOL
                + ". It is the session's own note, never a library artifact.\n";
    }
}
