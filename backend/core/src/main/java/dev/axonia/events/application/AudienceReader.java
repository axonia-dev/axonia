package dev.axonia.events.application;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.events.api.AudiencePerson;
import dev.axonia.events.api.SessionAudience;
import dev.axonia.events.application.port.out.AudienceStore;
import dev.axonia.events.application.port.out.CommunityAccess;
import dev.axonia.events.application.port.out.CurrentUser;
import dev.axonia.events.application.port.out.UserProfileAccess;
import dev.axonia.events.domain.SessionRecord;
import lombok.RequiredArgsConstructor;

/**
 * What the caller may know of a session's audience: the count for everyone once it is recorded, whether they were there
 * themselves, and the names only for an organizer or a member of a community that opened its audience.
 */
@Component
@RequiredArgsConstructor
public class AudienceReader {

    private final AudienceStore audienceStore;
    private final CommunityAccess communityAccess;
    private final UserProfileAccess userProfileAccess;
    private final CurrentUser currentUser;

    /** How many people each recorded session in a batch holds, in one read, for the list projections. */
    @Transactional(readOnly = true)
    public Map<Long, Integer> sizesOf(List<SessionRecord> sessions) {

        var recorded = sessions.stream().filter(s -> s.getAudienceRecordedAt() != null).map(SessionRecord::getId)
                .toList();
        if (recorded.isEmpty()) {
            return Map.of();
        }
        return audienceStore.sizes(sessions.getFirst().getOrganizationId(), recorded);
    }

    /**
     * A list row's audience: the count only, for any reader. Who asks is not known on every list path, so a list row
     * never names anybody nor marks the caller; the detail read does.
     */
    public static SessionAudience countOf(SessionRecord session, Map<Long, Integer> sizes) {

        if (session.getAudienceRecordedAt() == null) {
            return SessionAudience.NOT_RECORDED;
        }
        var guests = Objects.requireNonNullElse(session.getGuestCount(), 0);
        return SessionAudience.builder().recorded(true).attendedCount(sizes.getOrDefault(session.getId(), 0) + guests)
                .build();
    }

    @Transactional(readOnly = true)
    public SessionAudience audienceOf(SessionRecord session) {

        if (session.getAudienceRecordedAt() == null) {
            return SessionAudience.NOT_RECORDED;
        }
        var userId = currentUser.userId();
        var people = audienceStore.userIds(session.getOrganizationId(), session.getId());
        var guests = Objects.requireNonNullElse(session.getGuestCount(), 0);
        var audience = SessionAudience.builder().recorded(true).attendedCount(people.size() + guests)
                .selfAttended(people.contains(userId));
        if (!communityAccess.canViewAudience(session.getCommunityId(), userId)) {
            return audience.build();
        }
        var names = userProfileAccess.displayNames(session.getOrganizationId(), people);
        var named = people.stream().map(id -> new AudiencePerson(id, names.get(id)))
                .sorted(Comparator.comparing(AudiencePerson::name, String.CASE_INSENSITIVE_ORDER)).toList();
        return audience.people(named).guests(guests).build();
    }
}
