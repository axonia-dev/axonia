package dev.axonia.events.api;

import lombok.Builder;

/** A {@code null} part keeps the session's current one; a blank recording or note clears it. */
@Builder
public record WrapUpEdit(String recordingUrl, String notes, AudienceReferences audience) {
}
