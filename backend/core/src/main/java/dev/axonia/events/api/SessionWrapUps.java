package dev.axonia.events.api;

/**
 * Changing the wrap-up of a session already held: its recording link, note and audience, as the "After the session"
 * dialog does. Each part is optional: absent keeps what the session has, blank clears it.
 */
public interface SessionWrapUps {

    Session updateWrapUp(Long sessionId, WrapUpEdit edit);
}
