package dev.axonia.events.api;

/** Recording who was present at a session already held, replacing whatever audience it had. */
public interface SessionAudiences {

    Session recordAudience(Long sessionId, AudienceReferences request);
}
