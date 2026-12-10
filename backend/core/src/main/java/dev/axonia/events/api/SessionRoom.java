package dev.axonia.events.api;

import java.time.Instant;

public record SessionRoom(long id, String name, SessionRoomState state, Instant sentAt) {
}
