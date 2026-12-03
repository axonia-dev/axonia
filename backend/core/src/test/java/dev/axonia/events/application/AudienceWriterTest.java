package dev.axonia.events.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.community.api.MemberMatch;
import dev.axonia.events.api.AudienceReferences;
import dev.axonia.events.application.port.out.AudienceStore;
import dev.axonia.events.application.port.out.CommunityAccess;
import dev.axonia.events.application.port.out.CurrentUser;
import dev.axonia.events.application.port.out.OrganizationContext;
import dev.axonia.events.application.port.out.PresentPeople;
import dev.axonia.events.application.port.out.SessionStore;
import dev.axonia.events.domain.SectionRecord;
import dev.axonia.events.domain.SessionRecord;
import dev.axonia.events.domain.SessionRecordMother;
import dev.axonia.events.domain.SlotPresenter;
import dev.axonia.events.domain.SlotRecord;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.error.ValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@MockitoSettings
class AudienceWriterTest {

    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");

    @Mock
    private AudienceStore audienceStore;

    @Mock
    private SessionStore sessionStore;

    @Mock
    private SessionAuthorizer sessionAuthorizer;

    @Mock
    private CommunityAccess communityAccess;

    @Mock
    private PresentPeople presentPeople;

    @Mock
    private CurrentUser currentUser;

    @Mock
    private OrganizationContext organizationContext;

    private AudienceWriter sut;

    @BeforeEach
    void wire() {

        sut = new AudienceWriter(audienceStore, sessionStore, sessionAuthorizer, communityAccess, presentPeople,
                currentUser, organizationContext, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void record_storesPeopleAndPresentersAndStampsGuests() {

        // given
        var session = heldSessionPresentedBy("carol");
        when(audienceStore.userIds("default", 7L)).thenReturn(List.of());
        when(presentPeople.presentAmong("default", List.of("alice", "bob"))).thenReturn(Set.of("alice", "bob"));

        // when
        var actual = sut.record(session, new AudienceRequest(List.of("bob", "alice"), 2));

        // then
        verify(audienceStore).replace("default", 7L, Set.of("alice", "bob", "carol"));
        assertThat(actual.getGuestCount()).isEqualTo(2);
        assertThat(actual.getAudienceRecordedAt()).isEqualTo(NOW);
    }

    @Test
    void record_emptyAudienceIsStillRecorded() {

        // given
        var session = heldSessionPresentedBy();
        when(audienceStore.userIds("default", 7L)).thenReturn(List.of());

        // when
        var actual = sut.record(session, new AudienceRequest(null, null));

        // then
        verify(audienceStore).replace("default", 7L, Set.of());
        verify(presentPeople, never()).presentAmong(anyString(), any());
        assertThat(actual.getGuestCount()).isZero();
        assertThat(actual.getAudienceRecordedAt()).isEqualTo(NOW);
    }

    @Test
    void record_newPersonOutsideTheOrganizationRejected() {

        // given
        var session = heldSessionPresentedBy();
        when(audienceStore.userIds("default", 7L)).thenReturn(List.of());
        when(presentPeople.presentAmong("default", List.of("ghost"))).thenReturn(Set.of());

        // when / then
        assertThatThrownBy(() -> sut.record(session, new AudienceRequest(List.of("ghost"), 0)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("ghost").extracting("code")
                .isEqualTo("AUDIENCE_UNKNOWN_PEOPLE");
        verify(audienceStore, never()).replace(any(), any(), any());
    }

    @Test
    void record_storedPersonWhoNoLongerResolvesIsKept() {

        // given
        var session = heldSessionPresentedBy();
        when(audienceStore.userIds("default", 7L)).thenReturn(List.of("erased:1", "gone"));

        // when
        sut.record(session, new AudienceRequest(List.of("erased:1", "gone"), 0));

        // then
        verify(presentPeople, never()).presentAmong(anyString(), any());
        verify(audienceStore).replace("default", 7L, Set.of("erased:1", "gone"));
    }

    @Test
    void record_negativeGuestsRejected() {

        // given
        var session = heldSessionPresentedBy();

        // when / then
        assertThatThrownBy(() -> sut.record(session, new AudienceRequest(List.of(), -1)))
                .isInstanceOf(ValidationException.class).extracting("code").isEqualTo("AUDIENCE_GUESTS_NEGATIVE");
        verify(audienceStore, never()).replace(any(), any(), any());
    }

    @Test
    void resolve_matchesReferencesAndKeepsStoredIds() {

        // given
        givenOrganizerOfSession();
        when(audienceStore.userIds("default", 7L)).thenReturn(List.of("erased:1"));
        when(communityAccess.resolvePerson(1L, "Bob Example")).thenReturn(new MemberMatch.Matched("bob"));

        // when
        var actual = sut.resolve(7L, AudienceReferences.builder()
                .people(java.util.Arrays.asList(" Bob Example ", "erased:1", null, " ")).build());

        // then
        assertThat(actual).isEqualTo(new AudienceRequest(List.of("bob", "erased:1"), 0));
    }

    @Test
    void resolve_anyUnresolvedReferenceRefusesAndListsThem() {

        // given
        givenOrganizerOfSession();
        when(audienceStore.userIds("default", 7L)).thenReturn(List.of());
        when(communityAccess.resolvePerson(1L, "Bob Example")).thenReturn(new MemberMatch.Matched("bob"));
        when(communityAccess.resolvePerson(1L, "Nobody")).thenReturn(new MemberMatch.NotFound());
        when(communityAccess.resolvePerson(1L, "Sam")).thenReturn(new MemberMatch.Ambiguous(2));

        // when / then
        assertThatThrownBy(() -> sut.resolve(7L,
                AudienceReferences.builder().people(List.of("Bob Example", "Nobody", "Sam")).guests(4).build()))
                .isInstanceOf(ValidationException.class).hasMessageContaining("[Nobody, Sam]")
                .hasMessageNotContaining("Bob").extracting("code").isEqualTo("AUDIENCE_UNRESOLVED");
    }

    @Test
    void resolve_nonOrganizerRefusedBeforeAnyLookup() {

        // given
        var session = SessionRecordMother.any().id(7L).status("HELD").build();
        when(organizationContext.organizationId()).thenReturn("default");
        when(sessionStore.findByOrganizationIdAndId("default", 7L)).thenReturn(Optional.of(session));
        when(currentUser.userId()).thenReturn("member");
        doThrow(new ForbiddenException("Only an organizer may do this")).when(sessionAuthorizer)
                .requireOrganizer(session, "member");

        // when / then
        assertThatThrownBy(() -> sut.resolve(7L, AudienceReferences.builder().people(List.of("Bob")).build()))
                .isInstanceOf(ForbiddenException.class);
        verify(communityAccess, never()).resolvePerson(any(Long.class), any());
    }

    @Test
    void resolve_unknownSessionNotFound() {

        // given
        when(organizationContext.organizationId()).thenReturn("default");
        when(sessionStore.findByOrganizationIdAndId("default", 9L)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> sut.resolve(9L, AudienceReferences.builder().build()))
                .isInstanceOf(NotFoundException.class);
    }

    private void givenOrganizerOfSession() {

        when(organizationContext.organizationId()).thenReturn("default");
        when(sessionStore.findByOrganizationIdAndId("default", 7L))
                .thenReturn(Optional.of(SessionRecordMother.any().id(7L).communityId(1L).status("HELD").build()));
        when(currentUser.userId()).thenReturn("orga");
    }

    private static SessionRecord heldSessionPresentedBy(String... presenters) {

        var slot = SlotRecord.builder().id(11L).presenters(Set.of(java.util.Arrays.stream(presenters)
                .map(id -> SlotPresenter.builder().userId(id).build()).toArray(SlotPresenter[]::new))).build();
        var section = SectionRecord.builder().id(21L).slots(List.of(slot)).build();
        return SessionRecordMother.any().id(7L).status("HELD").sections(List.of(section)).build();
    }
}
