package dev.axonia.agent.adapter.in.mcp;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import dev.axonia.agent.application.ToolCallRecorder;
import dev.axonia.agent.application.port.out.ToolCallAudit;
import dev.axonia.events.api.AudiencePerson;
import dev.axonia.events.api.AudienceReferences;
import dev.axonia.events.api.ReleaseState;
import dev.axonia.events.api.ReleaseStatus;
import dev.axonia.events.api.Session;
import dev.axonia.events.api.SessionAudience;
import dev.axonia.events.api.SessionAudiences;
import dev.axonia.events.api.SessionClosure;
import dev.axonia.events.api.SessionClosureRequest;
import dev.axonia.events.api.SessionStatus;
import dev.axonia.events.api.SessionWrapUps;
import dev.axonia.events.api.WrapUpEdit;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@MockitoSettings
class WrapUpToolsTest {

    @Mock
    ToolCallAudit auditRepo;
    @Mock
    SessionClosure sessionClosure;
    @Mock
    SessionWrapUps sessionWrapUps;
    @Mock
    SessionAudiences sessionAudiences;

    WrapUpTools sut;

    @BeforeEach
    void setUp() {
        var support = new AgentToolSupport(new AgentScopeGate(),
                new ToolCallRecorder(auditRepo, Clock.fixed(Instant.parse("2026-07-07T09:00:00Z"), ZoneOffset.UTC)));
        sut = new WrapUpTools(support, sessionClosure, sessionWrapUps, sessionAudiences);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    /** Replaces the SecurityContext with a token carrying exactly the given scope codes. */
    private void authenticateWithScopes(String... scopes) {
        var jwt = Jwt.withTokenValue("t").header("alg", "none").subject("u-1").claim("org", "default")
                .claim("scopes", List.of(scopes)).claim("tokenId", 7L).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }

    @Test
    void closeSession_closesAsHeld_withNoWrapUpUnlessAskedFor_andReportsTheOutcome() {
        authenticateWithScopes("schedule:manage");
        given(sessionClosure.closeAsHeld(eq(42L), any(SessionClosureRequest.class)))
                .willReturn(Session.builder().id(42L).status(SessionStatus.HELD).recordingUrl("https://v.example/42")
                        .wrapUpStatus(ReleaseStatus.builder().state(ReleaseState.OFF).build()).build());

        var result = sut
                .closeSession(new WrapUpTools.CloseSessionParams(42L, null, "https://v.example/42", null, null, null));

        assertThat(result)
                .isEqualTo(new WrapUpTools.ClosedSessionView(42L, "HELD", "https://v.example/42", "OFF", null, null));
        var captor = ArgumentCaptor.forClass(SessionClosureRequest.class);
        verify(sessionClosure).closeAsHeld(eq(42L), captor.capture());
        assertThat(captor.getValue()).as("an omitted wrapUp must never mail the community")
                .isEqualTo(SessionClosureRequest.builder().wrapUp(false).recordingUrl("https://v.example/42").build());
    }

    @Test
    void closeSession_carriesAnExplicitWrapUpAndNotes() {
        authenticateWithScopes("schedule:manage");
        var releaseAt = Instant.parse("2026-11-06T09:00:00Z");
        given(sessionClosure.closeAsHeld(eq(42L), any(SessionClosureRequest.class))).willReturn(
                Session.builder().id(42L).status(SessionStatus.HELD).recordingUrl("").wrapUpReleaseAt(releaseAt)
                        .wrapUpStatus(ReleaseStatus.builder().state(ReleaseState.SCHEDULED).build()).build());

        var result = sut.closeSession(new WrapUpTools.CloseSessionParams(42L, true, null, "Great turnout", null, null));

        assertThat(result)
                .isEqualTo(new WrapUpTools.ClosedSessionView(42L, "HELD", null, "SCHEDULED", releaseAt, null));
        verify(sessionClosure).closeAsHeld(42L,
                SessionClosureRequest.builder().wrapUp(true).notes("Great turnout").build());
    }

    @Test
    void closeSession_recordsTheAudienceInTheSameStepAndEchoesIt() {
        authenticateWithScopes("schedule:manage");
        var audience = SessionAudience.builder().recorded(true).attendedCount(3)
                .people(List.of(new AudiencePerson("u-2", "Alice Dupont"))).guests(2).build();
        given(sessionClosure.closeAsHeld(eq(42L), any(SessionClosureRequest.class))).willReturn(Session.builder()
                .id(42L).status(SessionStatus.HELD).recordingUrl("")
                .wrapUpStatus(ReleaseStatus.builder().state(ReleaseState.OFF).build()).audience(audience).build());

        var result = sut
                .closeSession(new WrapUpTools.CloseSessionParams(42L, null, null, null, List.of("Alice Dupont"), 2));

        assertThat(result.audience()).isEqualTo(new WrapUpTools.RecordedAudienceView(List.of("Alice Dupont"), 2, 3));
        verify(sessionClosure).closeAsHeld(42L, SessionClosureRequest.builder().wrapUp(false)
                .audience(AudienceReferences.builder().people(List.of("Alice Dupont")).guests(2).build()).build());
    }

    @Test
    void closeSession_withoutAnAudienceRecordsNone() {
        authenticateWithScopes("schedule:manage");
        given(sessionClosure.closeAsHeld(eq(42L), any(SessionClosureRequest.class)))
                .willReturn(Session.builder().id(42L).status(SessionStatus.HELD).recordingUrl("")
                        .wrapUpStatus(ReleaseStatus.builder().state(ReleaseState.OFF).build())
                        .audience(SessionAudience.NOT_RECORDED).build());

        var result = sut.closeSession(new WrapUpTools.CloseSessionParams(42L, null, null, null, null, null));

        assertThat(result.audience()).isNull();
    }

    @Test
    void recordAudience_replacesItAndEchoesTheNamesAndGuests() {
        authenticateWithScopes("schedule:manage");
        var references = AudienceReferences.builder().people(List.of("alice@example.test")).guests(1).build();
        given(sessionAudiences.recordAudience(42L, references))
                .willReturn(
                        Session.builder().id(42L)
                                .audience(SessionAudience.builder().recorded(true).attendedCount(2)
                                        .people(List.of(new AudiencePerson("u-2", "Alice Dupont"))).guests(1).build())
                                .build());

        var result = sut.recordAudience(42L, List.of("alice@example.test"), 1);

        assertThat(result).isEqualTo(new WrapUpTools.RecordedAudienceView(List.of("Alice Dupont"), 1, 2));
    }

    @Test
    void recordAudience_unresolvedReferenceComesBackListed() {
        authenticateWithScopes("schedule:manage");
        given(sessionAudiences.recordAudience(eq(42L), any())).willThrow(new ValidationException("AUDIENCE_UNRESOLVED",
                "Nothing was recorded. These references match nobody: [Nobody]"));

        assertThatThrownBy(() -> sut.recordAudience(42L, List.of("Nobody"), null))
                .isInstanceOf(AgentToolException.class).hasMessageContaining("[Nobody]");
    }

    @Test
    void recordAudience_refusedWithoutScheduleManageScope() {
        authenticateWithScopes("read");

        assertThatThrownBy(() -> sut.recordAudience(42L, List.of("Alice"), null)).isInstanceOf(AgentToolException.class)
                .hasMessageContaining("schedule:manage");
        verifyNoInteractions(sessionAudiences);
    }

    @Test
    void recordAudience_namesNobodyToACallerWhoMayNotSeeThem() {
        authenticateWithScopes("schedule:manage");
        given(sessionAudiences.recordAudience(eq(42L), any())).willReturn(Session.builder().id(42L)
                .audience(SessionAudience.builder().recorded(true).attendedCount(2).build()).build());

        var result = sut.recordAudience(42L, List.of(), null);

        assertThat(result).isEqualTo(new WrapUpTools.RecordedAudienceView(List.of(), null, 2));
    }

    @Test
    void closeSession_saysWhyANotYetStartedSessionCannotBeClosed() {
        authenticateWithScopes("schedule:manage");
        given(sessionClosure.closeAsHeld(eq(42L), any(SessionClosureRequest.class)))
                .willThrow(new ConflictException("SESSION_NOT_YET_DUE", "A session cannot be closed before it starts"));

        assertThatThrownBy(
                () -> sut.closeSession(new WrapUpTools.CloseSessionParams(42L, null, null, null, null, null)))
                .isInstanceOf(AgentToolException.class).hasMessage("A session cannot be closed before it starts");
    }

    @Test
    void closeSession_refusedWithoutScheduleManageScope() {
        authenticateWithScopes("read", "session:delete");

        assertThatThrownBy(
                () -> sut.closeSession(new WrapUpTools.CloseSessionParams(42L, null, null, null, null, null)))
                .isInstanceOf(AgentToolException.class).hasMessageContaining("schedule:manage");
        verifyNoInteractions(sessionClosure);
    }

    @Test
    void closeSession_onASessionAlreadyClosed_pointsAtTheWrapUpUpdate() {
        authenticateWithScopes("schedule:manage");
        given(sessionClosure.closeAsHeld(eq(42L), any(SessionClosureRequest.class)))
                .willThrow(new ConflictException("SESSION_ALREADY_CLOSED", "This session has already been closed"));

        assertThatThrownBy(() -> sut
                .closeSession(new WrapUpTools.CloseSessionParams(42L, null, "https://v.example/42", null, null, null)))
                .isInstanceOf(AgentToolException.class)
                .hasMessage("This session has already been closed. To set or change its recording link, note or "
                        + "audience, use session.updateWrapUp.");
    }

    @Test
    void updateWrapUp_passesOnlyWhatIsGiven_andReportsTheWrapUp() {
        authenticateWithScopes("schedule:manage");
        given(sessionWrapUps.updateWrapUp(eq(42L), any(WrapUpEdit.class)))
                .willReturn(Session.builder().id(42L).status(SessionStatus.HELD).recordingUrl("https://v.example/42")
                        .notes("Shipped").audience(SessionAudience.NOT_RECORDED).build());

        var result = sut
                .updateWrapUp(new WrapUpTools.UpdateWrapUpParams(42L, "https://v.example/42", "Shipped", null, null));

        assertThat(result).isEqualTo(new WrapUpTools.WrapUpView(42L, "https://v.example/42", "Shipped", null));
        var captor = ArgumentCaptor.forClass(WrapUpEdit.class);
        verify(sessionWrapUps).updateWrapUp(eq(42L), captor.capture());
        assertThat(captor.getValue()).as("no audience given keeps the one recorded")
                .isEqualTo(WrapUpEdit.builder().recordingUrl("https://v.example/42").notes("Shipped").build());
    }

    @Test
    void updateWrapUp_replacesTheAudienceWhenOneIsGiven_andReportsAnEmptyWrapUpAsAbsent() {
        authenticateWithScopes("schedule:manage");
        var audience = SessionAudience.builder().recorded(true).attendedCount(1)
                .people(List.of(new AudiencePerson("u-2", "Alice Dupont"))).guests(0).build();
        given(sessionWrapUps.updateWrapUp(eq(42L), any(WrapUpEdit.class))).willReturn(Session.builder().id(42L)
                .status(SessionStatus.HELD).recordingUrl("").notes("").audience(audience).build());

        var result = sut
                .updateWrapUp(new WrapUpTools.UpdateWrapUpParams(42L, null, null, List.of("Alice Dupont"), null));

        assertThat(result).isEqualTo(new WrapUpTools.WrapUpView(42L, null, null,
                new WrapUpTools.RecordedAudienceView(List.of("Alice Dupont"), 0, 1)));
        verify(sessionWrapUps).updateWrapUp(42L, WrapUpEdit.builder()
                .audience(AudienceReferences.builder().people(List.of("Alice Dupont")).build()).build());
    }

    @Test
    void updateWrapUp_onASessionNotYetHeld_pointsAtClose() {
        authenticateWithScopes("schedule:manage");
        given(sessionWrapUps.updateWrapUp(eq(42L), any(WrapUpEdit.class))).willThrow(
                new ConflictException("SESSION_NOT_HELD", "Follow-up can only be recorded after the session is held"));

        assertThatThrownBy(() -> sut.updateWrapUp(new WrapUpTools.UpdateWrapUpParams(42L, null, "Shipped", null, null)))
                .isInstanceOf(AgentToolException.class)
                .hasMessage("Follow-up can only be recorded after the session is held. Close it first with "
                        + "session.close, which sets its recording link, note and audience in the same step.");
    }

    @Test
    void updateWrapUp_refusedWithoutScheduleManageScope() {
        authenticateWithScopes("read");

        assertThatThrownBy(() -> sut.updateWrapUp(new WrapUpTools.UpdateWrapUpParams(42L, null, "Shipped", null, null)))
                .isInstanceOf(AgentToolException.class).hasMessageContaining("schedule:manage");
        verifyNoInteractions(sessionWrapUps);
    }
}
