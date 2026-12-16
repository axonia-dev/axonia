package dev.axonia.agent.adapter.in.mcp;

import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import dev.axonia.agent.domain.AgentScope;
import dev.axonia.events.api.AudiencePerson;
import dev.axonia.events.api.AudienceReferences;
import dev.axonia.events.api.Session;
import dev.axonia.events.api.SessionAudience;
import dev.axonia.events.api.SessionAudiences;
import dev.axonia.events.api.SessionClosure;
import dev.axonia.events.api.SessionClosureRequest;
import dev.axonia.events.api.SessionWrapUps;
import dev.axonia.events.api.WrapUpEdit;
import dev.axonia.shared.api.error.ConflictException;
import lombok.RequiredArgsConstructor;

/**
 * The session wrap-up tools, the agent's side of the "After the session" dialog: closing a session as held with its
 * recording link, note and audience, changing them once it is held, and recording its audience alone.
 *
 * <p>
 * An agent asked to "add the recording and notes" of a session tends to reach for the library instead, so every
 * description here names the dialog, and the refusals point at the tool that works next.
 */
@Component
@RequiredArgsConstructor
class WrapUpTools {

    static final String CLOSE_TOOL = "session.close";
    static final String UPDATE_TOOL = "session.updateWrapUp";

    private static final String RECORDING_URL = "Optional http(s) link to the recording of the whole session, shown "
            + "on the session as its Recording. A recording of one talk belongs in the library instead: "
            + "library.contribute, then session.attachArtifact with that slot's id.";

    private static final String NOTES = "Optional note, shown on the held session and in its wrap-up email. Markdown "
            + "bold, italics, links and bullet or numbered lists render as such; anything else stays the text "
            + "written. Written from a transcript, make it a recap that fits a small box, about 80 words: one "
            + "sentence with the headline, 3 to 5 bullets each opening with a bold label and one short sentence, then "
            + "one line with the single most important action. Only outcomes, decisions and actions: no background, "
            + "no who-said-what, no headings or tables, a plain dash and never an em dash.";

    private static final String AUDIENCE_PEOPLE = "Who was present, from the meeting's attendance or transcript: "
            + "display names, emails or user ids, resolved like a presenter against everyone in the organization. "
            + "If any one matches nobody or more than one person, nothing is stored and the error lists them: retry "
            + "with each placed exactly through community.people, or counted in guests instead. Presenters of the "
            + "session's slots are always counted as present.";

    private static final String AUDIENCE_GUESTS = "How many present people could not be matched to anyone in the "
            + "organization. Only the number is stored, never their names. Defaults to 0.";

    private static final String ALREADY_CLOSED_HINT = "To set or change its recording link, note or audience, use "
            + UPDATE_TOOL + ".";

    private static final String NOT_HELD_HINT = "Close it first with " + CLOSE_TOOL
            + ", which sets its recording link, note and audience in the same step.";

    private final AgentToolSupport support;
    private final SessionClosure sessionClosure;
    private final SessionWrapUps sessionWrapUps;
    private final SessionAudiences sessionAudiences;

    /** Grouped into one record (rather than six method params) to stay under the parameter-count limit. */
    record CloseSessionParams(@McpToolParam(description = "Session id", required = true) Long sessionId,
            @McpToolParam(description = "true to email every member a wrap-up of the session once the community's "
                    + "grace period has passed. Omit it, or pass false, and no wrap-up is ever sent for this session, "
                    + "which is what a backfilled session wants. Set it only for a session that has just "
                    + "happened.", required = false) Boolean wrapUp,
            @McpToolParam(description = RECORDING_URL, required = false) String recordingUrl,
            @McpToolParam(description = NOTES, required = false) String notes,
            @McpToolParam(description = AUDIENCE_PEOPLE, required = false) List<String> audience,
            @McpToolParam(description = AUDIENCE_GUESTS, required = false) Integer guests) {
    }

    /** Grouped into one record (rather than five method params) to stay under the parameter-count limit. */
    record UpdateWrapUpParams(@McpToolParam(description = "Session id", required = true) Long sessionId,
            @McpToolParam(description = RECORDING_URL
                    + " Omit it to keep the current link; an empty string clears it.", required = false) String recordingUrl,
            @McpToolParam(description = NOTES
                    + " Omit it to keep the current note; an empty string clears it.", required = false) String notes,
            @McpToolParam(description = AUDIENCE_PEOPLE + " Omit it, and guests, to keep the current audience; "
                    + "passing either replaces the whole audience, so pass everyone.", required = false) List<String> audience,
            @McpToolParam(description = AUDIENCE_GUESTS, required = false) Integer guests) {
    }

    /** The audience a tool stored: the names of the people present and the guests nobody could be matched to. */
    record RecordedAudienceView(List<String> people, Integer guests, Integer attendedCount) {

        static RecordedAudienceView of(SessionAudience audience) {

            var people = audience.people() == null
                    ? List.<String>of()
                    : audience.people().stream().map(AudiencePerson::name).toList();
            return new RecordedAudienceView(people, audience.guests(), audience.attendedCount());
        }

        static RecordedAudienceView ofRecorded(SessionAudience audience) {

            return audience == null || !audience.recorded() ? null : of(audience);
        }
    }

    /**
     * {@code wrapUp} is the wrap-up's release state as the session page shows it: {@code OFF} means no wrap-up will be
     * sent, {@code SCHEDULED} that it goes out at {@code wrapUpReleaseAt}.
     */
    record ClosedSessionView(Long sessionId, String status, String recordingUrl, String wrapUp, Instant wrapUpReleaseAt,
            RecordedAudienceView audience) {
    }

    record WrapUpView(Long sessionId, String recordingUrl, String notes, RecordedAudienceView audience) {
    }

    @McpTool(name = CLOSE_TOOL, description = "Wrap up a session: sets the recording link, note and audience (the "
            + "'After the session' dialog) and marks it HELD, so its talks count as given. This is where the "
            + "recording and notes of a whole session go, for a session that just happened as for the last step of a "
            + "backfill after session.create, session.addSection and session.addSlot. No wrap-up email is sent "
            + "unless wrapUp is true. Organizers only, and not before the session has started. A session is closed "
            + "once: on a session already HELD, set or change its recording link, note or audience with " + UPDATE_TOOL
            + ". A session that never took place is not closed: remove it with "
            + "session.delete.", annotations = @McpAnnotations(readOnlyHint = false, destructiveHint = false, idempotentHint = false))
    public ClosedSessionView closeSession(
            @McpToolParam(description = "How the session went", required = true) CloseSessionParams params) {
        return support.run(CLOSE_TOOL, AgentScope.SCHEDULE_MANAGE, () -> {
            var closed = hinting("SESSION_ALREADY_CLOSED", ALREADY_CLOSED_HINT,
                    () -> sessionClosure.closeAsHeld(params.sessionId(),
                            SessionClosureRequest.builder().wrapUp(Boolean.TRUE.equals(params.wrapUp()))
                                    .recordingUrl(params.recordingUrl()).notes(params.notes())
                                    .audience(audienceOf(params.audience(), params.guests())).build()));
            return new ClosedSessionView(closed.id(), String.valueOf(closed.status()),
                    AgentToolSupport.blankAsAbsent(closed.recordingUrl()),
                    String.valueOf(closed.wrapUpStatus().state()), closed.wrapUpReleaseAt(),
                    RecordedAudienceView.ofRecorded(closed.audience()));
        });
    }

    @McpTool(name = UPDATE_TOOL, description = "Change the wrap-up of a session already HELD: its recording link, "
            + "note and audience, as the 'After the session' dialog edits them. Use it to add or correct the "
            + "recording or notes of a whole session after " + CLOSE_TOOL + ". Every part is optional: an omitted "
            + "one keeps what the session has. Organizers only. It never sends a wrap-up email. On a session not "
            + "yet HELD, use " + CLOSE_TOOL
            + " instead.", annotations = @McpAnnotations(readOnlyHint = false, destructiveHint = true, idempotentHint = true))
    public WrapUpView updateWrapUp(
            @McpToolParam(description = "What to change", required = true) UpdateWrapUpParams params) {
        return support.run(UPDATE_TOOL, AgentScope.SCHEDULE_MANAGE, () -> {
            var updated = hinting("SESSION_NOT_HELD", NOT_HELD_HINT,
                    () -> sessionWrapUps.updateWrapUp(params.sessionId(),
                            WrapUpEdit.builder().recordingUrl(params.recordingUrl()).notes(params.notes())
                                    .audience(audienceOf(params.audience(), params.guests())).build()));
            return new WrapUpView(updated.id(), AgentToolSupport.blankAsAbsent(updated.recordingUrl()),
                    AgentToolSupport.blankAsAbsent(updated.notes()),
                    RecordedAudienceView.ofRecorded(updated.audience()));
        });
    }

    @McpTool(name = "session.recordAudience", description = "Record who was present at a session already held, for "
            + "example from the meeting's transcript. Replaces the session's whole audience, people and guests, so "
            + "pass everyone each time. Answers with the names stored and the guest count. Organizers only. It never "
            + "changes who said they were going. To set the recording link and note as well, use " + UPDATE_TOOL
            + ", which takes the audience too; " + CLOSE_TOOL
            + " sets all three when closing.", annotations = @McpAnnotations(readOnlyHint = false, destructiveHint = true, idempotentHint = true))
    public RecordedAudienceView recordAudience(
            @McpToolParam(description = "Session id", required = true) Long sessionId,
            @McpToolParam(description = AUDIENCE_PEOPLE, required = true) List<String> audience,
            @McpToolParam(description = AUDIENCE_GUESTS, required = false) Integer guests) {
        return support.run("session.recordAudience", AgentScope.SCHEDULE_MANAGE, () -> {
            var recorded = sessionAudiences.recordAudience(sessionId,
                    AudienceReferences.builder().people(audience).guests(guests).build());
            return RecordedAudienceView.of(recorded.audience());
        });
    }

    /** Absent when neither part is given, so a call without them leaves the audience as it is. */
    private static AudienceReferences audienceOf(List<String> people, Integer guests) {

        if (people == null && guests == null) {
            return null;
        }
        return AudienceReferences.builder().people(people).guests(guests).build();
    }

    /** Adds to the domain's refusal the tool that works instead, so the agent's next call is the right one. */
    private static Session hinting(String code, String hint, Supplier<Session> write) {

        try {
            return write.get();
        } catch (ConflictException e) {
            if (code.equals(e.getCode())) {
                throw new ConflictException(code, e.getMessage() + ". " + hint);
            }
            throw e;
        }
    }
}
