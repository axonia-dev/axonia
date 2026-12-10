package dev.axonia.communication.api;

import java.time.Instant;

public record RoomOutcome(long destinationId, OutboxStatus status, SuppressionReason reason, Instant sentAt) {
}
