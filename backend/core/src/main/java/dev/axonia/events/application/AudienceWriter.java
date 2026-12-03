package dev.axonia.events.application;

import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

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
import dev.axonia.events.domain.SlotPresenter;
import dev.axonia.events.domain.SlotRecord;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.error.ValidationException;
import lombok.RequiredArgsConstructor;

/**
 * Writes a held session's audience as a whole: the people present and the guests nobody could match. The session's
 * presenters are present by definition and always kept. A person newly named must be somebody of the Organization; a
 * person already in the audience is kept as named even after they left or were erased, so a re-save never shrinks it.
 */
@Component
@RequiredArgsConstructor
public class AudienceWriter {

    private final AudienceStore audienceStore;
    private final SessionStore sessionStore;
    private final SessionAuthorizer sessionAuthorizer;
    private final CommunityAccess communityAccess;
    private final PresentPeople presentPeople;
    private final CurrentUser currentUser;
    private final OrganizationContext organizationContext;
    private final Clock clock;

    /**
     * Stores the audience's people and answers the session carrying its guests and the moment it was recorded, for the
     * caller to save with whatever else it writes in the same step.
     */
    @Transactional
    public SessionRecord record(SessionRecord session, AudienceRequest request) {

        var guests = Objects.requireNonNullElse(request.guests(), 0);
        if (guests < 0) {
            throw new ValidationException("AUDIENCE_GUESTS_NEGATIVE", "guests must be zero or more");
        }
        var organizationId = session.getOrganizationId();
        var known = new LinkedHashSet<>(audienceStore.userIds(organizationId, session.getId()));
        known.addAll(presenters(session));
        var people = new TreeSet<>(Objects.requireNonNullElse(request.people(), List.<String>of()));
        requireInOrganization(organizationId, people.stream().filter(id -> !known.contains(id)).toList());
        people.addAll(presenters(session));
        audienceStore.replace(organizationId, session.getId(), people);
        return session.toBuilder().guestCount(guests).audienceRecordedAt(clock.instant()).build();
    }

    /**
     * Turns an agent's references into user ids, for an organizer of the session only. A reference naming somebody
     * already in the audience is kept as it is; any other must resolve to exactly one person, or nothing is written and
     * every reference that did not is listed back.
     */
    @Transactional(readOnly = true)
    public AudienceRequest resolve(Long sessionId, AudienceReferences references) {

        var organizationId = organizationContext.organizationId();
        var session = sessionStore.findByOrganizationIdAndId(organizationId, sessionId)
                .orElseThrow(() -> new NotFoundException("Session not found: " + sessionId));
        sessionAuthorizer.requireOrganizer(session, currentUser.userId());
        var stored = Set.copyOf(audienceStore.userIds(organizationId, sessionId));
        var people = new LinkedHashSet<String>();
        var unresolved = new LinkedHashSet<String>();
        references.people().stream().map(String::strip).filter(ref -> !ref.isEmpty()).forEach(ref -> {
            if (stored.contains(ref)) {
                people.add(ref);
            } else if (communityAccess.resolvePerson(session.getCommunityId(),
                    ref) instanceof MemberMatch.Matched matched) {
                people.add(matched.userId());
            } else {
                unresolved.add(ref);
            }
        });
        if (!unresolved.isEmpty()) {
            throw new ValidationException("AUDIENCE_UNRESOLVED",
                    "Nothing was recorded. These references match nobody or more than one person: " + unresolved
                            + ". Name them exactly with community.people, or count them among the guests.");
        }
        return new AudienceRequest(List.copyOf(people), Objects.requireNonNullElse(references.guests(), 0));
    }

    private void requireInOrganization(String organizationId, List<String> added) {

        if (added.isEmpty()) {
            return;
        }
        var present = presentPeople.presentAmong(organizationId, added);
        var unknown = added.stream().filter(id -> !present.contains(id)).toList();
        if (!unknown.isEmpty()) {
            throw new ValidationException("AUDIENCE_UNKNOWN_PEOPLE",
                    "Not people of this organization: " + String.join(", ", unknown));
        }
    }

    private static Set<String> presenters(SessionRecord session) {

        return Objects.requireNonNullElse(session.getSections(), List.<SectionRecord>of()).stream()
                .flatMap(section -> Objects.requireNonNullElse(section.getSlots(), List.<SlotRecord>of()).stream())
                .flatMap(slot -> Objects.requireNonNullElse(slot.getPresenters(), Set.<SlotPresenter>of()).stream())
                .map(SlotPresenter::getUserId).collect(Collectors.toSet());
    }
}
