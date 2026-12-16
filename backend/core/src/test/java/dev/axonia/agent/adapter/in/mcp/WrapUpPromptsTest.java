package dev.axonia.agent.adapter.in.mcp;

import org.junit.jupiter.api.Test;

import io.modelcontextprotocol.spec.McpSchema.Role;
import io.modelcontextprotocol.spec.McpSchema.TextContent;

import static org.assertj.core.api.Assertions.assertThat;

class WrapUpPromptsTest {

    private final WrapUpPrompts sut = new WrapUpPrompts();

    @Test
    void recap_asksForTheRecapOfTheTranscript_andNothingMore() {

        var result = sut.recap("We picked Kafka.", null);

        assertThat(result.messages()).singleElement().satisfies(message -> {
            assertThat(message.role()).isEqualTo(Role.USER);
            var text = ((TextContent) message.content()).text();
            assertThat(text).startsWith(WrapUpPrompts.RECAP_INSTRUCTIONS)
                    .endsWith("<transcript>\nWe picked Kafka.\n</transcript>\n").doesNotContain("session.");
        });
    }

    @Test
    void recap_forASession_offersToSaveItAsThatSessionsNote() {

        var text = ((TextContent) sut.recap("We picked Kafka.", " 42 ").messages().getFirst().content()).text();

        assertThat(text).contains("save the recap as the note of session 42,", "session.updateWrapUp if it is HELD",
                "otherwise with session.close", "never a library artifact");
    }

    @Test
    void recap_forABlankSessionId_offersNothing() {

        var text = ((TextContent) sut.recap("We picked Kafka.", " ").messages().getFirst().content()).text();

        assertThat(text).doesNotContain("session.");
    }
}
