package dev.axonia.communication.api;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ChatSideStateTest {

    @Test
    void unsettledStatusesArePending() {

        assertThat(ChatSideState.of("PENDING", null)).isEqualTo(ChatSideState.PENDING);
        assertThat(ChatSideState.of("SENDING", null)).isEqualTo(ChatSideState.PENDING);
        assertThat(ChatSideState.of("FAILED", null)).isEqualTo(ChatSideState.PENDING);
    }

    @Test
    void expandedAndNoDestinationSettle() {

        assertThat(ChatSideState.of("SUPPRESSED", "EXPANDED")).isEqualTo(ChatSideState.SETTLED);
        assertThat(ChatSideState.of("SUPPRESSED", "NO_DESTINATION")).isEqualTo(ChatSideState.SETTLED);
    }

    @Test
    void anyOtherEndIsStopped() {

        assertThat(ChatSideState.of("SUPPRESSED", "ORGANIZATION_OFF")).isEqualTo(ChatSideState.STOPPED);
        assertThat(ChatSideState.of("SUPPRESSED", null)).isEqualTo(ChatSideState.STOPPED);
        assertThat(ChatSideState.of("SENT", null)).isEqualTo(ChatSideState.STOPPED);
        assertThat(ChatSideState.of("ABANDONED", null)).isEqualTo(ChatSideState.STOPPED);
    }
}
