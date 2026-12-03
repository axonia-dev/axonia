package dev.axonia.events.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.data.domain.PageRequest;

import dev.axonia.community.api.CommunityIdentity;
import dev.axonia.events.api.AudienceReferences;
import dev.axonia.events.api.Session;
import dev.axonia.events.application.port.out.AudienceStore;
import dev.axonia.events.application.port.out.CommunityAccess;
import dev.axonia.events.application.port.out.CurrentUser;
import dev.axonia.events.application.port.out.OrganizationContext;
import dev.axonia.events.application.port.out.SessionStore;
import dev.axonia.events.domain.AttendedSession;
import dev.axonia.events.domain.AttendedSessionsQuery;
import dev.axonia.events.domain.SessionRecordMother;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.NotFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@MockitoSettings
class AudienceServiceTest {

    private static final Instant MAY = Instant.parse("2026-05-01T17:00:00Z");

    @Mock
    private AudienceWriter audienceWriter;

    @Mock
    private AudienceStore audienceStore;

    @Mock
    private SessionStore sessionStore;

    @Mock
    private SessionMapper sessionMapper;

    @Mock
    private CommunityAccess communityAccess;

    @Mock
    private CurrentUser currentUser;

    @Mock
    private OrganizationContext organizationContext;

    @InjectMocks
    private AudienceService sut;

    @Test
    void recordAudience_replacesTheAudienceOfAHeldSession() {

        // given
        var references = AudienceReferences.builder().people(List.of("Bob")).guests(1).build();
        var request = new AudienceRequest(List.of("bob"), 1);
        var session = SessionRecordMother.any().id(7L).status("HELD").build();
        var recorded = session.toBuilder().guestCount(1).audienceRecordedAt(MAY).build();
        var detail = Session.builder().id(7L).build();
        when(organizationContext.organizationId()).thenReturn("default");
        when(audienceWriter.resolve(7L, references)).thenReturn(request);
        when(sessionStore.findByOrganizationIdAndId("default", 7L)).thenReturn(Optional.of(session));
        when(sessionMapper.isHeld(session)).thenReturn(true);
        when(audienceWriter.record(session, request)).thenReturn(recorded);
        when(sessionStore.save(recorded)).thenReturn(recorded);
        when(sessionMapper.toSessionDetail(recorded)).thenReturn(detail);

        // when
        var actual = sut.recordAudience(7L, references);

        // then
        assertThat(actual).isSameAs(detail);
    }

    @Test
    void recordAudience_notHeldRefusedBeforeAnyReferenceIsResolved() {

        // given
        var references = AudienceReferences.builder().build();
        var session = SessionRecordMother.any().id(7L).build();
        when(organizationContext.organizationId()).thenReturn("default");
        when(sessionStore.findByOrganizationIdAndId("default", 7L)).thenReturn(Optional.of(session));

        // when / then
        assertThatThrownBy(() -> sut.recordAudience(7L, references)).isInstanceOf(ConflictException.class)
                .extracting("code").isEqualTo("SESSION_NOT_HELD");
        verify(audienceWriter, never()).resolve(any(), any());
        verify(audienceWriter, never()).record(any(), any());
    }

    @Test
    void recordAudience_unknownSessionNotFound() {

        // given
        var references = AudienceReferences.builder().build();
        when(organizationContext.organizationId()).thenReturn("default");
        when(sessionStore.findByOrganizationIdAndId("default", 7L)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> sut.recordAudience(7L, references)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void attendedByMe_namesEachSessionsCommunityOnce() {

        // given
        when(organizationContext.organizationId()).thenReturn("default");
        when(currentUser.userId()).thenReturn("alice");
        when(communityAccess.communityIdForSlug("backend-guild")).thenReturn(3L);
        var query = AttendedSessionsQuery.builder().organizationId("default").userId("alice").communityId(3L).offset(10)
                .limit(10).build();
        when(audienceStore.attended(query)).thenReturn(List.of(new AttendedSession(8L, 3L, "Kafka night", MAY),
                new AttendedSession(5L, 3L, "Session", MAY.minusSeconds(86_400))));
        when(audienceStore.countAttended(query)).thenReturn(12L);
        when(communityAccess.communityIdentity("default", 3L))
                .thenReturn(new CommunityIdentity("backend-guild", "Backend Guild", "#123456"));

        // when
        var actual = sut.attendedByMe("backend-guild", PageRequest.of(1, 10));

        // then
        assertThat(actual.getContent()).containsExactly(
                new AttendedSessionView(8L, "backend-guild", "Backend Guild", "Kafka night", MAY),
                new AttendedSessionView(5L, "backend-guild", "Backend Guild", "Session", MAY.minusSeconds(86_400)));
        assertThat(actual.getTotalElements()).isEqualTo(12L);
        verify(communityAccess, times(1)).communityIdentity("default", 3L);
    }

    @Test
    void attendedByMe_withoutCommunityReadsAcrossTheOrganization() {

        // given
        when(organizationContext.organizationId()).thenReturn("default");
        when(currentUser.userId()).thenReturn("alice");
        var query = AttendedSessionsQuery.builder().organizationId("default").userId("alice").offset(0).limit(20)
                .build();
        when(audienceStore.attended(query)).thenReturn(List.of());
        when(audienceStore.countAttended(query)).thenReturn(0L);

        // when
        var actual = sut.attendedByMe(null, PageRequest.of(0, 20));

        // then
        assertThat(actual.getContent()).isEmpty();
        verify(communityAccess, never()).communityIdForSlug(any());
    }
}
