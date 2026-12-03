package dev.axonia.events.application;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.events.api.AudiencePerson;
import dev.axonia.events.api.SessionAudience;
import dev.axonia.events.application.port.out.AudienceStore;
import dev.axonia.events.application.port.out.CommunityAccess;
import dev.axonia.events.application.port.out.CurrentUser;
import dev.axonia.events.application.port.out.UserProfileAccess;
import dev.axonia.events.domain.SessionRecord;
import dev.axonia.events.domain.SessionRecordMother;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@MockitoSettings
class AudienceReaderTest {

    @Mock
    private AudienceStore audienceStore;

    @Mock
    private CommunityAccess communityAccess;

    @Mock
    private UserProfileAccess userProfileAccess;

    @Mock
    private CurrentUser currentUser;

    @InjectMocks
    private AudienceReader sut;

    @Test
    void audienceOf_notRecordedReadsAsNone() {

        // given
        var session = SessionRecordMother.any().id(7L).status("HELD").build();

        // when
        var actual = sut.audienceOf(session);

        // then
        assertThat(actual).isEqualTo(SessionAudience.NOT_RECORDED);
        verify(audienceStore, never()).userIds(any(), any());
    }

    @Test
    void audienceOf_allowedCallerSeesTheNamedAudience() {

        // given
        var session = recordedSession(2);
        when(currentUser.userId()).thenReturn("orga");
        when(audienceStore.userIds("default", 7L)).thenReturn(List.of("alice", "bob"));
        when(communityAccess.canViewAudience(1L, "orga")).thenReturn(true);
        when(userProfileAccess.displayNames("default", List.of("alice", "bob")))
                .thenReturn(Map.of("bob", "bob Example", "alice", "Alice Example"));

        // when
        var actual = sut.audienceOf(session);

        // then
        assertThat(actual).isEqualTo(new SessionAudience(true, 4, false,
                List.of(new AudiencePerson("alice", "Alice Example"), new AudiencePerson("bob", "bob Example")), 2));
    }

    @Test
    void audienceOf_memberOfAClosedCommunitySeesTheCountAndThemselvesOnly() {

        // given
        var session = recordedSession(null);
        when(currentUser.userId()).thenReturn("alice");
        when(audienceStore.userIds("default", 7L)).thenReturn(List.of("alice", "bob"));
        when(communityAccess.canViewAudience(1L, "alice")).thenReturn(false);

        // when
        var actual = sut.audienceOf(session);

        // then
        assertThat(actual).isEqualTo(new SessionAudience(true, 2, true, null, null));
        verify(userProfileAccess, never()).displayNames(any(), any());
    }

    @Test
    void sizesOf_readsOnlyRecordedSessionsInOneQuery() {

        // given
        var recorded = recordedSession(1);
        var notRecorded = SessionRecordMother.any().id(8L).status("HELD").build();
        when(audienceStore.sizes("default", List.of(7L))).thenReturn(Map.of(7L, 3));

        // when
        var actual = sut.sizesOf(List.of(recorded, notRecorded));

        // then
        assertThat(actual).containsExactly(Map.entry(7L, 3));
    }

    @Test
    void sizesOf_withNothingRecordedReadsNothing() {

        // when
        var actual = sut.sizesOf(List.of(SessionRecordMother.any().id(8L).build()));

        // then
        assertThat(actual).isEmpty();
        verify(audienceStore, never()).sizes(any(), any());
    }

    @Test
    void countOf_aListRowCarriesTheCountAlone() {

        // when / then
        assertThat(AudienceReader.countOf(recordedSession(2), Map.of(7L, 3)))
                .isEqualTo(new SessionAudience(true, 5, false, null, null));
        assertThat(AudienceReader.countOf(recordedSession(null), Map.of()))
                .isEqualTo(new SessionAudience(true, 0, false, null, null));
        assertThat(AudienceReader.countOf(SessionRecordMother.any().id(7L).build(), Map.of()))
                .isEqualTo(SessionAudience.NOT_RECORDED);
    }

    private static SessionRecord recordedSession(Integer guests) {

        return SessionRecordMother.any().id(7L).communityId(1L).status("HELD").guestCount(guests)
                .audienceRecordedAt(Instant.parse("2026-12-03T10:00:00Z")).build();
    }
}
