package dev.axonia.agent.adapter.in.mcp;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import dev.axonia.agent.adapter.in.mcp.TagReports.Pending;
import dev.axonia.agent.adapter.in.mcp.TagReports.TagReportView;
import dev.axonia.agent.application.ToolCallRecorder;
import dev.axonia.agent.application.port.out.ToolCallAudit;
import dev.axonia.agent.domain.AgentScope;
import dev.axonia.community.api.CommunityRole;
import dev.axonia.community.api.Membership;
import dev.axonia.community.api.Memberships;
import dev.axonia.events.api.ActionItem;
import dev.axonia.events.api.ActionItems;
import dev.axonia.events.api.Attendance;
import dev.axonia.events.api.Attendances;
import dev.axonia.events.api.AudiencePerson;
import dev.axonia.events.api.AudienceReferences;
import dev.axonia.events.api.CreateOneOffRequest;
import dev.axonia.events.api.FeedbackImportRequest;
import dev.axonia.events.api.FeedbackImportResult;
import dev.axonia.events.api.PresenterAssignment;
import dev.axonia.events.api.PresenterResolution;
import dev.axonia.events.api.ProposeTopicRequest;
import dev.axonia.events.api.RaiseActionItemRequest;
import dev.axonia.events.api.RecordSlotRequest;
import dev.axonia.events.api.RecordedSlot;
import dev.axonia.events.api.ReleaseState;
import dev.axonia.events.api.ReleaseStatus;
import dev.axonia.events.api.ScheduledAt;
import dev.axonia.events.api.Section;
import dev.axonia.events.api.SectionTemplate;
import dev.axonia.events.api.Sections;
import dev.axonia.events.api.Session;
import dev.axonia.events.api.SessionAudience;
import dev.axonia.events.api.SessionAudiences;
import dev.axonia.events.api.SessionClosure;
import dev.axonia.events.api.SessionClosureRequest;
import dev.axonia.events.api.SessionDeletion;
import dev.axonia.events.api.SessionFeedbackImports;
import dev.axonia.events.api.SessionNaming;
import dev.axonia.events.api.SessionStatus;
import dev.axonia.events.api.Sessions;
import dev.axonia.events.api.Slot;
import dev.axonia.events.api.Slots;
import dev.axonia.events.api.Topic;
import dev.axonia.events.api.TopicKind;
import dev.axonia.events.api.Topics;
import dev.axonia.expertise.api.TagSnapshot;
import dev.axonia.knowledge.api.Artifact;
import dev.axonia.knowledge.api.Artifacts;
import dev.axonia.knowledge.api.AttachResourceRequest;
import dev.axonia.knowledge.api.Attachment;
import dev.axonia.knowledge.api.CreateArtifactRequest;
import dev.axonia.knowledge.api.Resources;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.error.ValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class WriteToolsTest {

    @Mock
    Artifacts artifacts;
    @Mock
    Topics topics;
    @Mock
    Slots slots;
    @Mock
    Attendances attendance;
    @Mock
    Memberships memberships;
    @Mock
    Resources resources;
    @Mock
    ToolCallAudit auditRepo;
    @Mock
    Sessions sessions;
    @Mock
    Sections sections;
    @Mock
    ActionItems actionItems;
    @Mock
    SessionDeletion sessionDeletion;
    @Mock
    SessionClosure sessionClosure;
    @Mock
    TagReports tagReports;
    @Mock
    SessionNaming sessionNaming;
    @Mock
    SessionFeedbackImports sessionFeedbackImports;

    @Mock
    SessionAudiences sessionAudiences;

    /** The community's tags before a write: kubernetes, with k8s merged into it. */
    private static final Pending PENDING = new Pending(
            new TagSnapshot(Set.of("kubernetes"), Map.of("k8s", "kubernetes")));

    /** The tags the domain stored, one new to the community and one merged away. */
    private static final List<String> STORED_TAGS = List.of("azure-pim", "k8s");

    /** What the tool must report for {@link #STORED_TAGS}, read against {@link #PENDING}. */
    private static final TagReportView TAG_REPORT = new TagReportView(List.of("azure-pim"),
            List.of(new TagReports.MergedTagView("k8s", "kubernetes")));

    WriteTools sut;

    @BeforeEach
    void setUp() {
        var support = new AgentToolSupport(new AgentScopeGate(),
                new ToolCallRecorder(auditRepo, Clock.fixed(Instant.parse("2026-07-07T09:00:00Z"), ZoneOffset.UTC)));
        sut = new WriteTools(support, artifacts, topics, slots, attendance, memberships, resources, sessions, sections,
                actionItems, sessionDeletion, sessionClosure, tagReports, sessionNaming, sessionFeedbackImports,
                sessionAudiences);
        lenient().when(tagReports.inCommunity(any(), any())).thenReturn(Pending.NOTHING);
        lenient().when(tagReports.inSession(any(), any())).thenReturn(Pending.NOTHING);
        authenticateWithScopes("library:contribute", "topic:propose", "actionItem:raise", "session:signup",
                "attendance:signal", "community:join");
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
    void contribute_buildsRequestAndCallsAndReturnsCompactResult() {
        when(artifacts.capture(eq("kafka-guild"), any(CreateArtifactRequest.class))).thenReturn(
                Artifact.builder().id(11L).title("Slides").url("https://x.dev/s").tags(STORED_TAGS).build());

        when(tagReports.inCommunity("kafka-guild", Set.of("kafka"))).thenReturn(PENDING);

        var result = sut.contribute(new WriteTools.ContributeParams("kafka-guild", "Slides", 2L, "https://x.dev/s",
                "notes", Set.of("kafka"), null));

        assertThat(result.tagReport()).isEqualTo(TAG_REPORT);
        assertThat(result.id()).isEqualTo(11L);
        assertThat(result.title()).isEqualTo("Slides");
        assertThat(result.url()).isEqualTo("https://x.dev/s");

        var captor = ArgumentCaptor.forClass(CreateArtifactRequest.class);
        verify(artifacts).capture(eq("kafka-guild"), captor.capture());
        assertThat(captor.getValue().title()).isEqualTo("Slides");
        assertThat(captor.getValue().typeId()).isEqualTo(2L);
        assertThat(captor.getValue().url()).isEqualTo("https://x.dev/s");
        assertThat(captor.getValue().description()).isEqualTo("notes");
        assertThat(captor.getValue().tags()).containsExactly("kafka");
        assertThat(captor.getValue().provenance()).isNull();
        assertThat(captor.getValue().contributor()).as("an omitted contributor means the caller").isNull();
    }

    /**
     * The point of the whole feature on the library side: an organizer migrating a community's history credits the
     * member whose work it was, and never themselves. The domain resolves the name; the tool's only job is to carry it.
     */
    @Test
    void contribute_carriesTheNamedContributor_soTheMigratorIsNotCreditedForIt() {
        when(artifacts.capture(eq("kafka-guild"), any(CreateArtifactRequest.class)))
                .thenReturn(Artifact.builder().id(11L).title("Slides").url("https://x.dev/s").build());

        sut.contribute(new WriteTools.ContributeParams("kafka-guild", "Slides", 2L, "https://x.dev/s", null, null,
                "Alice Dupont"));

        var captor = ArgumentCaptor.forClass(CreateArtifactRequest.class);
        verify(artifacts).capture(eq("kafka-guild"), captor.capture());
        assertThat(captor.getValue().contributor()).isEqualTo("Alice Dupont");
    }

    @Test
    void proposeTopic_mapsKindAndReturnsCompactResult() {
        when(topics.propose(eq("kafka-guild"), any(ProposeTopicRequest.class)))
                .thenReturn(Topic.builder().id(5L).title("Streams").kind(TopicKind.REQUEST).tags(STORED_TAGS).build());

        when(tagReports.inCommunity("kafka-guild", List.of("kafka"))).thenReturn(PENDING);

        var result = sut.proposeTopic(
                new WriteTools.ProposeTopicParams("kafka-guild", "REQUEST", "Streams", "desc", List.of("kafka"), null));

        assertThat(result.tagReport()).isEqualTo(TAG_REPORT);
        assertThat(result.id()).isEqualTo(5L);
        assertThat(result.title()).isEqualTo("Streams");
        assertThat(result.kind()).isEqualTo("REQUEST");

        var captor = ArgumentCaptor.forClass(ProposeTopicRequest.class);
        verify(topics).propose(eq("kafka-guild"), captor.capture());
        assertThat(captor.getValue().kind()).isEqualTo(TopicKind.REQUEST);
        assertThat(captor.getValue().title()).isEqualTo("Streams");
        assertThat(captor.getValue().description()).isEqualTo("desc");
        assertThat(captor.getValue().tags()).containsExactly("kafka");
        assertThat(captor.getValue().proposer()).as("an omitted proposer means the caller").isNull();
    }

    @Test
    void proposeTopic_carriesTheNamedProposer_soABackfilledOfferIsNotTheMigratorsOwn() {
        when(topics.propose(eq("kafka-guild"), any(ProposeTopicRequest.class)))
                .thenReturn(Topic.builder().id(5L).title("Streams").kind(TopicKind.OFFER).build());

        sut.proposeTopic(
                new WriteTools.ProposeTopicParams("kafka-guild", "OFFER", "Streams", null, null, "Alice Dupont"));

        var captor = ArgumentCaptor.forClass(ProposeTopicRequest.class);
        verify(topics).propose(eq("kafka-guild"), captor.capture());
        assertThat(captor.getValue().proposer()).isEqualTo("Alice Dupont");
    }

    /**
     * Action items are raised through ActionItems now, not proposed as a topic, so this tool must refuse the one kind
     * that used to reach Topics for that.
     */
    @Test
    void proposeTopic_refusesActionKind_soActionItemsCannotSneakThroughTheTopicService() {
        assertThatThrownBy(() -> sut
                .proposeTopic(new WriteTools.ProposeTopicParams("kafka-guild", "ACTION", "Streams", null, null, null)))
                .isInstanceOf(AgentToolException.class)
                .hasMessage("kind must be REQUEST or OFFER. Use actionItem.raise for operational work.");

        verifyNoInteractions(topics);
    }

    @Test
    void raiseActionItem_buildsRequestAndReturnsCompactResult() {
        when(actionItems.raise(eq("kafka-guild"), any(RaiseActionItemRequest.class)))
                .thenReturn(ActionItem.builder().id(8L).title("Rotate the certificate").assigneeUserId("u-2")
                        .dueDate(LocalDate.parse("2026-10-31")).tags(STORED_TAGS).build());

        when(tagReports.inCommunity("kafka-guild", List.of("tls"))).thenReturn(PENDING);

        var result = sut.raiseActionItem(new WriteTools.RaiseActionItemParams("kafka-guild", "Rotate the certificate",
                "before it expires", List.of("tls"), "Alice Dupont", "2026-10-31", 12L));

        assertThat(result).isEqualTo(new WriteTools.RaiseActionItemResult(8L, "Rotate the certificate", "u-2",
                LocalDate.parse("2026-10-31"), TAG_REPORT));

        var captor = ArgumentCaptor.forClass(RaiseActionItemRequest.class);
        verify(actionItems).raise(eq("kafka-guild"), captor.capture());
        assertThat(captor.getValue().title()).isEqualTo("Rotate the certificate");
        assertThat(captor.getValue().description()).isEqualTo("before it expires");
        assertThat(captor.getValue().tags()).containsExactly("tls");
        assertThat(captor.getValue().assignee()).isEqualTo("Alice Dupont");
        assertThat(captor.getValue().dueDate()).isEqualTo(LocalDate.parse("2026-10-31"));
        assertThat(captor.getValue().originSessionId()).isEqualTo(12L);
        assertThat(captor.getValue().checkpointSessionId()).as("an agent-raised item late-binds to the next session")
                .isNull();
    }

    @Test
    void raiseActionItem_withNoDueDateLeavesItUnset() {
        when(actionItems.raise(eq("kafka-guild"), any(RaiseActionItemRequest.class)))
                .thenReturn(ActionItem.builder().id(8L).title("Rotate the certificate").build());

        sut.raiseActionItem(new WriteTools.RaiseActionItemParams("kafka-guild", "Rotate the certificate", null, null,
                null, null, null));

        var captor = ArgumentCaptor.forClass(RaiseActionItemRequest.class);
        verify(actionItems).raise(eq("kafka-guild"), captor.capture());
        assertThat(captor.getValue().dueDate()).isNull();
    }

    @Test
    void raiseActionItem_refusesAMalformedDueDateWithoutCallingTheService() {
        assertThatThrownBy(() -> sut.raiseActionItem(new WriteTools.RaiseActionItemParams("kafka-guild", "Anything",
                null, null, null, "next tuesday", null))).isInstanceOf(AgentToolException.class)
                .hasMessage("dueDate must be an ISO date, yyyy-MM-dd.");

        verifyNoInteractions(actionItems);
    }

    @Test
    void signUp_callsServiceAndEchoesCoordinates() {
        when(slots.signUp(1L, 2L, 3L)).thenReturn(Session.builder().id(1L).build());

        var result = sut.signUp(1L, 2L, 3L);

        assertThat(result.sessionId()).isEqualTo(1L);
        assertThat(result.sectionId()).isEqualTo(2L);
        assertThat(result.slotId()).isEqualTo(3L);
        verify(slots).signUp(1L, 2L, 3L);
    }

    @Test
    void signalAttendance_returnsCompactResult() {
        var createdAt = Instant.parse("2026-07-07T09:00:00Z");
        when(attendance.signal(1L))
                .thenReturn(Attendance.builder().id(9L).sessionId(1L).userId("u-1").createdAt(createdAt).build());

        var result = sut.signalAttendance(1L);

        assertThat(result.id()).isEqualTo(9L);
        assertThat(result.sessionId()).isEqualTo(1L);
        assertThat(result.createdAt()).isEqualTo(createdAt);
        verify(attendance).signal(1L);
    }

    @Test
    void joinCommunity_returnsCompactResult() {
        var joinedAt = Instant.parse("2026-07-07T09:00:00Z");
        when(memberships.join("kafka-guild")).thenReturn(Membership.builder().id(4L).communityId(3L).userId("u-1")
                .role(CommunityRole.MEMBER).joinedAt(joinedAt).build());

        var result = sut.joinCommunity("kafka-guild");

        assertThat(result.id()).isEqualTo(4L);
        assertThat(result.communityId()).isEqualTo(3L);
        assertThat(result.role()).isEqualTo("MEMBER");
        assertThat(result.joinedAt()).isEqualTo(joinedAt);
        verify(memberships).join("kafka-guild");
    }

    @Test
    void attachArtifact_delegatesAndMapsResult() {
        authenticateWithScopes("session:attach");
        when(resources.attach("platform-guild", 42L, new AttachResourceRequest(null, 11L))).thenReturn(Attachment
                .builder().id(7L).artifactId(11L).sessionId(42L).segmentId(null).attachedByUserId("u-1").build());

        var result = sut.attachArtifact("platform-guild", 42L, null, 11L);

        assertThat(result.attachmentId()).isEqualTo(7L);
        assertThat(result.sessionId()).isEqualTo(42L);
        assertThat(result.artifactId()).isEqualTo(11L);
        assertThat(result.segmentId()).isNull();
        verify(resources).attach("platform-guild", 42L, new AttachResourceRequest(null, 11L));
    }

    @Test
    void attachArtifact_refusedWithoutSessionAttachScope() {
        authenticateWithScopes("read", "library:contribute");

        assertThatThrownBy(() -> sut.attachArtifact("platform-guild", 42L, null, 11L))
                .isInstanceOf(AgentToolException.class).hasMessageContaining("session:attach");
        verifyNoInteractions(resources);
    }

    /**
     * The five write tools that map 1:1 to their own service, paired with the scope each one must require.
     * {@code session:attach} / {@code session:detach} are deliberately excluded: both map to the same {@code resources}
     * service, so a per-scope {@code verifyNoInteractions(serviceFor(scope))} would be ambiguous between them. They are
     * pinned instead by their own dedicated tests. The four {@code schedule:manage} tools are excluded for the same
     * reason, doubly so: one scope covers four tools, and two of them ({@code session.addSlot}, {@code
     * slot.addPresenter}) share the {@code slots} service with {@code session.signup}. They too are pinned by their own
     * dedicated tests below.
     */
    private static final AgentScope[] WRITE_SCOPES = {AgentScope.LIBRARY_CONTRIBUTE, AgentScope.TOPIC_PROPOSE,
            AgentScope.ACTION_ITEM_RAISE, AgentScope.SESSION_SIGNUP, AgentScope.ATTENDANCE_SIGNAL,
            AgentScope.COMMUNITY_JOIN};

    static Stream<Arguments> writeTools() {
        return Arrays.stream(WRITE_SCOPES).map(Arguments::of);
    }

    /**
     * Pins each of the six 1:1 tools to its own scope: granting the OTHER five scopes but not the tool's own must deny
     * the call. This is the property that would break if a tool were wired to the wrong scope (the happy-path tests
     * grant every scope and so cannot catch such a mis-wiring).
     */
    @ParameterizedTest
    @MethodSource("writeTools")
    void tool_isDeniedWhenTokenLacksItsOwnScope_andNeverCallsService(AgentScope ownScope) {
        var otherScopes = Arrays.stream(WRITE_SCOPES).filter(s -> s != ownScope).map(AgentScope::code)
                .toArray(String[]::new);
        authenticateWithScopes(otherScopes);

        assertThatThrownBy(() -> invoke(ownScope)).isInstanceOf(AgentToolException.class);
        verifyNoInteractions(serviceFor(ownScope));
    }

    private void invoke(AgentScope scope) {
        Consumer<WriteTools> action = switch (scope) {
            case LIBRARY_CONTRIBUTE -> tools -> tools.contribute(
                    new WriteTools.ContributeParams("kafka-guild", "Slides", 2L, "https://x.dev/s", null, null, null));
            case TOPIC_PROPOSE -> tools -> tools.proposeTopic(
                    new WriteTools.ProposeTopicParams("kafka-guild", "REQUEST", "Streams", null, null, null));
            case ACTION_ITEM_RAISE -> tools -> tools.raiseActionItem(
                    new WriteTools.RaiseActionItemParams("kafka-guild", "Anything", null, null, null, null, null));
            case SESSION_SIGNUP -> tools -> tools.signUp(1L, 2L, 3L);
            case ATTENDANCE_SIGNAL -> tools -> tools.signalAttendance(1L);
            case COMMUNITY_JOIN -> tools -> tools.joinCommunity("kafka-guild");
            default -> throw new IllegalArgumentException("not a write tool: " + scope);
        };
        action.accept(sut);
    }

    private Object serviceFor(AgentScope scope) {
        return switch (scope) {
            case LIBRARY_CONTRIBUTE -> artifacts;
            case TOPIC_PROPOSE -> topics;
            case ACTION_ITEM_RAISE -> actionItems;
            case SESSION_SIGNUP -> slots;
            case ATTENDANCE_SIGNAL -> attendance;
            case COMMUNITY_JOIN -> memberships;
            default -> throw new IllegalArgumentException("not a write tool: " + scope);
        };
    }

    @Test
    void detachArtifact_delegatesAndEchoesWhatItRemoved() {
        authenticateWithScopes("session:detach");

        var result = sut.detachArtifact("kafka-guild", 100L, 7L, 9L);

        assertThat(result).isEqualTo(new WriteTools.DetachResult(100L, 9L, 7L));
        verify(resources).detach("kafka-guild", 100L, 9L, 7L);
    }

    @Test
    void detachArtifact_sessionLevelRow_passesNoSegment() {
        authenticateWithScopes("session:detach");

        sut.detachArtifact("kafka-guild", 100L, null, 9L);

        verify(resources).detach("kafka-guild", 100L, 9L, null);
    }

    @Test
    void detachArtifact_refusedWithAttachScopeOnly() {
        authenticateWithScopes("read", "session:attach");

        assertThatThrownBy(() -> sut.detachArtifact("kafka-guild", 100L, 7L, 9L)).isInstanceOf(AgentToolException.class)
                .hasMessageContaining("session:detach");
        verifyNoInteractions(resources);
    }

    @Test
    void detachArtifact_mapsNotOnTheSessionToAgentSafeMessage() {
        authenticateWithScopes("session:detach");
        doThrow(new NotFoundException("Artifact is not on this session: 9")).when(resources).detach("kafka-guild", 100L,
                9L, 7L);

        assertThatThrownBy(() -> sut.detachArtifact("kafka-guild", 100L, 7L, 9L)).isInstanceOf(AgentToolException.class)
                .hasMessage("That item was not found.");
    }

    @Test
    void removeArtifact_delegatesAndEchoesTheRemovedId() {
        authenticateWithScopes("library:remove");

        var result = sut.removeArtifact(9L);

        assertThat(result).isEqualTo(new WriteTools.RemovedArtifactView(9L));
        verify(artifacts).remove(9L);
    }

    @Test
    void removeArtifact_refusedWithLibraryContributeOnly() {
        authenticateWithScopes("read", "library:contribute");

        assertThatThrownBy(() -> sut.removeArtifact(9L)).isInstanceOf(AgentToolException.class)
                .hasMessageContaining("library:remove");
        verifyNoInteractions(artifacts);
    }

    @Test
    void removeArtifact_refusesAnotherMembersArtifactWithoutLeakingWhy() {
        authenticateWithScopes("library:remove");
        doThrow(new ForbiddenException("Not the contributor")).when(artifacts).remove(9L);

        assertThatThrownBy(() -> sut.removeArtifact(9L)).isInstanceOf(AgentToolException.class)
                .hasMessage("You are not a member of this community, or not permitted to do this.");
    }

    @Test
    void deleteSession_delegatesAndEchoesTheDeletedId() {
        authenticateWithScopes("session:delete");

        var result = sut.deleteSession(42L);

        assertThat(result).isEqualTo(new WriteTools.DeletedSessionView(42L));
        verify(sessionDeletion).delete(42L);
    }

    @Test
    void deleteSession_refusedWithScheduleManageOnly() {
        authenticateWithScopes("read", "schedule:manage");

        assertThatThrownBy(() -> sut.deleteSession(42L)).isInstanceOf(AgentToolException.class)
                .hasMessageContaining("session:delete");
        verifyNoInteractions(sessionDeletion);
    }

    @Test
    void deleteSession_tellsWhyAHeldSessionStays() {
        authenticateWithScopes("session:delete");
        doThrow(new ConflictException("SESSION_ALREADY_HELD", "A held session cannot be deleted")).when(sessionDeletion)
                .delete(42L);

        assertThatThrownBy(() -> sut.deleteSession(42L)).isInstanceOf(AgentToolException.class)
                .hasMessage("A held session cannot be deleted");
    }

    @Test
    void closeSession_closesAsHeld_withNoWrapUpUnlessAskedFor_andReportsTheOutcome() {
        authenticateWithScopes("schedule:manage");
        given(sessionClosure.closeAsHeld(eq(42L), any(SessionClosureRequest.class)))
                .willReturn(Session.builder().id(42L).status(SessionStatus.HELD).recordingUrl("https://v.example/42")
                        .wrapUpStatus(ReleaseStatus.builder().state(ReleaseState.OFF).build()).build());

        var result = sut
                .closeSession(new WriteTools.CloseSessionParams(42L, null, "https://v.example/42", null, null, null));

        assertThat(result)
                .isEqualTo(new WriteTools.ClosedSessionView(42L, "HELD", "https://v.example/42", "OFF", null, null));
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

        var result = sut.closeSession(new WriteTools.CloseSessionParams(42L, true, null, "Great turnout", null, null));

        assertThat(result).isEqualTo(new WriteTools.ClosedSessionView(42L, "HELD", null, "SCHEDULED", releaseAt, null));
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
                .closeSession(new WriteTools.CloseSessionParams(42L, null, null, null, List.of("Alice Dupont"), 2));

        assertThat(result.audience()).isEqualTo(new WriteTools.RecordedAudienceView(List.of("Alice Dupont"), 2, 3));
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

        var result = sut.closeSession(new WriteTools.CloseSessionParams(42L, null, null, null, null, null));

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

        assertThat(result).isEqualTo(new WriteTools.RecordedAudienceView(List.of("Alice Dupont"), 1, 2));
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

        assertThat(result).isEqualTo(new WriteTools.RecordedAudienceView(List.of(), null, 2));
    }

    @Test
    void closeSession_saysWhyANotYetStartedSessionCannotBeClosed() {
        authenticateWithScopes("schedule:manage");
        given(sessionClosure.closeAsHeld(eq(42L), any(SessionClosureRequest.class)))
                .willThrow(new ConflictException("SESSION_NOT_YET_DUE", "A session cannot be closed before it starts"));

        assertThatThrownBy(() -> sut.closeSession(new WriteTools.CloseSessionParams(42L, null, null, null, null, null)))
                .isInstanceOf(AgentToolException.class).hasMessage("A session cannot be closed before it starts");
    }

    @Test
    void closeSession_refusedWithoutScheduleManageScope() {
        authenticateWithScopes("read", "session:delete");

        assertThatThrownBy(() -> sut.closeSession(new WriteTools.CloseSessionParams(42L, null, null, null, null, null)))
                .isInstanceOf(AgentToolException.class).hasMessageContaining("schedule:manage");
        verifyNoInteractions(sessionClosure);
    }

    @Test
    void importFeedback_carriesTheFormAsGivenAndReportsTheOutcome() {
        // given
        authenticateWithScopes("schedule:manage");
        given(sessionFeedbackImports.importFeedback(eq(42L), any(FeedbackImportRequest.class)))
                .willReturn(new FeedbackImportResult(42L, 3, 2, true));

        // when
        var result = sut.importFeedback(new WriteTools.ImportFeedbackParams(42L, 5, "Microsoft Forms",
                List.of(new WriteTools.ImportedAnswerParam(5, 4), new WriteTools.ImportedAnswerParam(3, null),
                        new WriteTools.ImportedAnswerParam(4, 5))));

        // then
        assertThat(result).isEqualTo(new WriteTools.ImportedFeedbackView(42L, 3, 2, true));
        verify(sessionFeedbackImports).importFeedback(42L,
                FeedbackImportRequest.builder().scale(5).source("Microsoft Forms")
                        .answers(List.of(new FeedbackImportRequest.Answer(5, 4),
                                new FeedbackImportRequest.Answer(3, null), new FeedbackImportRequest.Answer(4, 5)))
                        .build());
    }

    /** A missing list must reach the domain as missing, never as the empty list that removes an import. */
    @Test
    void importFeedback_leavesAMissingListAndScaleForTheDomainToRefuse() {
        // given
        authenticateWithScopes("schedule:manage");
        given(sessionFeedbackImports.importFeedback(eq(42L), any(FeedbackImportRequest.class)))
                .willThrow(new ValidationException("FEEDBACK_ANSWERS_REQUIRED", "answers is required"));

        // when / then
        assertThatThrownBy(() -> sut.importFeedback(new WriteTools.ImportFeedbackParams(42L, null, null, null)))
                .isInstanceOf(AgentToolException.class).hasMessage("answers is required");
        verify(sessionFeedbackImports).importFeedback(42L, FeedbackImportRequest.builder().scale(0).build());
    }

    @Test
    void importFeedback_passesANullAnswerOnForTheDomainToRefuse() {
        // given
        authenticateWithScopes("schedule:manage");
        var answers = new ArrayList<WriteTools.ImportedAnswerParam>();
        answers.add(null);
        given(sessionFeedbackImports.importFeedback(eq(42L), any(FeedbackImportRequest.class)))
                .willReturn(new FeedbackImportResult(42L, 0, 0, false));

        // when
        sut.importFeedback(new WriteTools.ImportFeedbackParams(42L, 10, "Forms", answers));

        // then
        var captor = ArgumentCaptor.forClass(FeedbackImportRequest.class);
        verify(sessionFeedbackImports).importFeedback(eq(42L), captor.capture());
        assertThat(captor.getValue().answers()).containsExactly((FeedbackImportRequest.Answer) null);
    }

    @Test
    void importFeedback_saysWhyAnOpenWindowRefuses() {
        // given
        authenticateWithScopes("schedule:manage");
        given(sessionFeedbackImports.importFeedback(eq(42L), any(FeedbackImportRequest.class)))
                .willThrow(new ConflictException("FEEDBACK_WINDOW_OPEN", "The feedback window is still open"));

        // when / then
        assertThatThrownBy(() -> sut.importFeedback(new WriteTools.ImportFeedbackParams(42L, 5, "Forms", List.of())))
                .isInstanceOf(AgentToolException.class).hasMessage("The feedback window is still open");
    }

    @Test
    void importFeedback_refusedWithoutScheduleManageScope() {
        // given
        authenticateWithScopes("read", "session:delete");

        // when / then
        assertThatThrownBy(() -> sut.importFeedback(new WriteTools.ImportFeedbackParams(42L, 5, "Forms", List.of())))
                .isInstanceOf(AgentToolException.class).hasMessageContaining("schedule:manage");
        verifyNoInteractions(sessionFeedbackImports);
    }

    /** A session whose section holds an untagged slot beside slot {@code slotId}, which carries the stored tags. */
    private static Session sessionWithTaggedSlot(Long slotId) {
        var slots = List.of(Slot.builder().id(slotId + 1).tags(List.of("other")).build(),
                Slot.builder().id(slotId).tags(STORED_TAGS).build());
        return Session.builder().id(42L)
                .sections(List.of(Section.builder().id(7L).sectionTypeId(3L).slots(slots).build())).build();
    }

    @Test
    void renameSession_namesAHeldPastSessionAndAnswersBothTitles() {
        authenticateWithScopes("schedule:manage");
        given(sessionNaming.rename(42L, "S26E10 - DevTool")).willReturn(Session.builder().id(42L)
                .title("S26E10 - DevTool").displayTitle("S26E10 - DevTool").status(SessionStatus.HELD).build());

        var result = sut.renameSession(42L, "S26E10 - DevTool");

        assertThat(result).isEqualTo(new WriteTools.RenamedSessionView(42L, "S26E10 - DevTool", "S26E10 - DevTool"));
    }

    @Test
    void renameSession_clearsTheTitleAndReportsTheNameTheSessionFallsBackTo() {
        authenticateWithScopes("schedule:manage");
        given(sessionNaming.rename(42L, null))
                .willReturn(Session.builder().id(42L).title(null).displayTitle("Kafka 101").build());

        var result = sut.renameSession(42L, null);

        assertThat(result).isEqualTo(new WriteTools.RenamedSessionView(42L, null, "Kafka 101"));
    }

    @Test
    void renameSession_refusedWithoutScheduleManageScope() {
        authenticateWithScopes("read");

        assertThatThrownBy(() -> sut.renameSession(42L, "S26E10 - DevTool")).isInstanceOf(AgentToolException.class)
                .hasMessageContaining("schedule:manage");
        verifyNoInteractions(sessionNaming);
    }

    @Test
    void renameSession_tellsAnAgentWithoutScheduleRightsWhy() {
        authenticateWithScopes("schedule:manage");
        given(sessionNaming.rename(42L, "Mine now"))
                .willThrow(new ForbiddenException("Managing the schedule requires schedule-management rights"));

        assertThatThrownBy(() -> sut.renameSession(42L, "Mine now")).isInstanceOf(AgentToolException.class);
    }

    private static Session aSession() {
        return Session.builder().id(42L).title("Guild #42").build();
    }

    private static Session sessionWith(Long id, String title, Instant scheduledAt, SessionStatus status) {
        return Session.builder().id(id).title(title).scheduledAt(scheduledAt).status(status).build();
    }

    private static Session sessionWithSection(Long sectionId, String sectionTitle) {
        return Session.builder().id(42L)
                .sections(List.of(Section.builder().id(sectionId).sectionTypeId(3L).title(sectionTitle).build()))
                .build();
    }

    @Test
    void createSession_createsAOneOffAtAPastDate_forBackfill() {

        authenticateWithScopes("schedule:manage");
        var pastDate = Instant.parse("2025-03-14T17:00:00Z");
        given(sessions.createOneOff(eq("guild"), any(CreateOneOffRequest.class)))
                .willReturn(sessionWith(42L, "Guild #42", pastDate, SessionStatus.HELD));

        var result = sut
                .createSession(new WriteTools.CreateSessionParams("guild", "Guild #42", "2025-03-14T17:00:00Z", 60));

        assertThat(result.sessionId()).isEqualTo(42L);
        assertThat(result.status()).isEqualTo("HELD");
    }

    /**
     * The one behavioural conversion in this tool. Its own parameter is an absolute ISO instant; the request the events
     * context now takes is a civil date, a wall clock and the zone that clock is read in. The three have to compose
     * back to exactly the moment the caller named, so the whole triple is asserted and then round-tripped through
     * {@code ZoneId.of} - a conversion that read the clock in the machine's own zone while still labelling it
     * {@code UTC} would produce a perfectly plausible-looking date here and silently move every backfilled session.
     */
    @Test
    void createSession_statesTheAgentsInstantAsTheWallClockAndZoneItAlreadyWas() {

        authenticateWithScopes("schedule:manage");
        var named = Instant.parse("2025-03-14T17:00:00Z");
        given(sessions.createOneOff(eq("guild"), any(CreateOneOffRequest.class)))
                .willReturn(sessionWith(42L, "Guild #42", named, SessionStatus.HELD));

        sut.createSession(new WriteTools.CreateSessionParams("guild", "Guild #42", "2025-03-14T17:00:00Z", 60));

        var captor = ArgumentCaptor.forClass(CreateOneOffRequest.class);
        verify(sessions).createOneOff(eq("guild"), captor.capture());
        var at = captor.getValue().scheduledAt();
        assertThat(ZonedDateTime.of(at.date(), at.time(), ZoneId.of(at.zone())).toInstant()).isEqualTo(named);
        assertThat(at).isEqualTo(new ScheduledAt(LocalDate.of(2025, 3, 14), LocalTime.of(17, 0), "UTC"));
    }

    @Test
    void createSession_refusedWithoutScheduleManageScope() {
        authenticateWithScopes("read");

        assertThatThrownBy(() -> sut
                .createSession(new WriteTools.CreateSessionParams("guild", "Guild #42", "2025-03-14T17:00:00Z", 60)))
                .isInstanceOf(AgentToolException.class).hasMessageContaining("schedule:manage");
        verifyNoInteractions(sessions);
    }

    @Test
    void addSection_addsASectionToASession() {

        authenticateWithScopes("schedule:manage");
        given(sections.addSection(eq(42L), any(SectionTemplate.class))).willReturn(sessionWithSection(7L, "Talks"));

        var result = sut.addSection(42L, 3L, "Talks", 30);

        assertThat(result.sectionId()).isEqualTo(7L);
    }

    @Test
    void addSection_refusedWithoutScheduleManageScope() {
        authenticateWithScopes("read");

        assertThatThrownBy(() -> sut.addSection(42L, 3L, "Talks", 30)).isInstanceOf(AgentToolException.class)
                .hasMessageContaining("schedule:manage");
        verifyNoInteractions(sections);
    }

    @Test
    void addSlot_recordsTheNamedPresenters_andReportsTheOnesItCouldNotPlace() {

        authenticateWithScopes("schedule:manage");
        given(slots.recordSlot(eq(42L), eq(7L), any(RecordSlotRequest.class))).willReturn(
                new RecordedSlot(aSession(), 9L, PresenterResolution.builder().assigned(List.of("Alice Dupont"))
                        .unmatched(List.of("J. Smith")).ambiguous(List.of("Bob")).build()));

        var result = sut.addSlot(new WriteTools.AddSlotParams(42L, 7L, "Kafka 101", 15, null,
                List.of("Alice Dupont", "J. Smith", "Bob"), null));

        assertThat(result.slotId()).isEqualTo(9L);
        assertThat(result.assigned()).containsExactly("Alice Dupont");
        assertThat(result.unmatched()).containsExactly("J. Smith");
        assertThat(result.ambiguous()).containsExactly("Bob");

        // The single most important behaviour of this tool: it must record the NAMED presenters, never the caller.
        // addSlot() would silently credit whoever ran the migration, so the Slots api this tool holds does not offer
        // it; recordSlot() is the only path that resolves the free-text names instead.
        verify(slots).recordSlot(eq(42L), eq(7L), any(RecordSlotRequest.class));
    }

    /**
     * A recorded slot was never proposed, so it has no topic to inherit a subject from. Without its own tags it teaches
     * the expertise graph nothing, and a backfilled history stays invisible to it.
     */
    @Test
    void addSlot_carriesTheTags_soABackfilledTalkHasASubject() {

        authenticateWithScopes("schedule:manage");
        given(slots.recordSlot(eq(42L), eq(7L), any(RecordSlotRequest.class)))
                .willReturn(new RecordedSlot(sessionWithTaggedSlot(9L), 9L, PresenterResolution.builder()
                        .assigned(List.of("Alice Dupont")).unmatched(List.of()).ambiguous(List.of()).build()));

        when(tagReports.inSession(42L, List.of("kafka", "streaming"))).thenReturn(PENDING);

        var result = sut.addSlot(new WriteTools.AddSlotParams(42L, 7L, "Kafka 101", 15, null, List.of("Alice Dupont"),
                List.of("kafka", "streaming")));

        assertThat(result.tagReport()).as("the agent learns which of its tags were new to the community")
                .isEqualTo(TAG_REPORT);
        var captor = ArgumentCaptor.forClass(RecordSlotRequest.class);
        verify(slots).recordSlot(eq(42L), eq(7L), captor.capture());
        assertThat(captor.getValue().tags()).containsExactly("kafka", "streaming");
    }

    @Test
    void addSlot_withoutTags_recordsAnUntaggedSlotRatherThanFailing() {

        authenticateWithScopes("schedule:manage");
        given(slots.recordSlot(eq(42L), eq(7L), any(RecordSlotRequest.class)))
                .willReturn(new RecordedSlot(aSession(), 9L, PresenterResolution.empty()));

        sut.addSlot(new WriteTools.AddSlotParams(42L, 7L, "Kafka 101", 15, null, List.of(), null));

        var captor = ArgumentCaptor.forClass(RecordSlotRequest.class);
        verify(slots).recordSlot(eq(42L), eq(7L), captor.capture());
        assertThat(captor.getValue().tags()).isEmpty();
    }

    @Test
    void addSlot_refusedWithoutScheduleManageScope() {
        authenticateWithScopes("read");

        assertThatThrownBy(() -> sut
                .addSlot(new WriteTools.AddSlotParams(42L, 7L, "Kafka 101", 15, null, List.of("Alice Dupont"), null)))
                .isInstanceOf(AgentToolException.class).hasMessageContaining("schedule:manage");
        verifyNoInteractions(slots);
    }

    @Test
    void addPresenter_reportsAnUnplaceableName_ratherThanFailing() {

        authenticateWithScopes("schedule:manage");
        given(slots.addPresenter(42L, 7L, 9L, "J. Smith"))
                .willReturn(new PresenterAssignment(aSession(), false, PresenterAssignment.NOT_FOUND, 0));

        var result = sut.addPresenter(42L, 7L, 9L, "J. Smith");

        assertThat(result.assigned()).isFalse();
        assertThat(result.reason()).isEqualTo("NOT_FOUND");
        assertThat(result.candidates()).isZero();
    }

    @Test
    void addPresenter_tellsTheAgentHowManyMembersAnAmbiguousNameMatched() {

        // An agent told only "AMBIGUOUS" cannot tell two namesakes from a query that was simply too vague, and so
        // cannot decide whether to ask a human or just try a fuller name.
        authenticateWithScopes("schedule:manage");
        given(slots.addPresenter(42L, 7L, 9L, "Bob"))
                .willReturn(new PresenterAssignment(aSession(), false, PresenterAssignment.AMBIGUOUS, 2));

        var result = sut.addPresenter(42L, 7L, 9L, "Bob");

        assertThat(result.assigned()).isFalse();
        assertThat(result.reason()).isEqualTo("AMBIGUOUS");
        assertThat(result.candidates()).isEqualTo(2);
    }

    @Test
    void addPresenter_refusedWithoutScheduleManageScope() {
        authenticateWithScopes("read");

        assertThatThrownBy(() -> sut.addPresenter(42L, 7L, 9L, "J. Smith")).isInstanceOf(AgentToolException.class)
                .hasMessageContaining("schedule:manage");
        verifyNoInteractions(slots);
    }
}
