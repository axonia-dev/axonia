package dev.axonia.communication.api;

public enum ChatSideState {
    NONE, PENDING, SETTLED, STOPPED;

    public static ChatSideState of(String placeholderStatus, String suppressedReason) {

        return switch (OutboxStatus.valueOf(placeholderStatus)) {
            case PENDING, SENDING, FAILED -> PENDING;
            case SUPPRESSED -> settles(suppressedReason) ? SETTLED : STOPPED;
            case SENT, ABANDONED -> STOPPED;
        };
    }

    private static boolean settles(String suppressedReason) {

        return SuppressionReason.EXPANDED.name().equals(suppressedReason)
                || SuppressionReason.NO_DESTINATION.name().equals(suppressedReason);
    }
}
