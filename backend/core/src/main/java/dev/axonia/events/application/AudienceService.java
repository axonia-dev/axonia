package dev.axonia.events.application;

import java.util.HashMap;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.community.api.CommunityIdentity;
import dev.axonia.events.api.AudienceReferences;
import dev.axonia.events.api.Session;
import dev.axonia.events.api.SessionAudiences;
import dev.axonia.events.application.port.out.AudienceStore;
import dev.axonia.events.application.port.out.CommunityAccess;
import dev.axonia.events.application.port.out.CurrentUser;
import dev.axonia.events.application.port.out.OrganizationContext;
import dev.axonia.events.application.port.out.SessionStore;
import dev.axonia.events.domain.AttendedSessionsQuery;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.NotFoundException;
import lombok.RequiredArgsConstructor;

/** A held session's audience after the fact: an agent recording it, and each person reading what they attended. */
@Service
@RequiredArgsConstructor
public class AudienceService implements SessionAudiences {

    private final AudienceWriter audienceWriter;
    private final AudienceStore audienceStore;
    private final SessionStore sessionStore;
    private final SessionMapper sessionMapper;
    private final CommunityAccess communityAccess;
    private final CurrentUser currentUser;
    private final OrganizationContext organizationContext;

    @Override
    @Transactional
    public Session recordAudience(Long sessionId, AudienceReferences references) {

        var session = sessionStore.findByOrganizationIdAndId(organizationContext.organizationId(), sessionId)
                .orElseThrow(() -> new NotFoundException("Session not found: " + sessionId));
        if (!sessionMapper.isHeld(session)) {
            throw new ConflictException("SESSION_NOT_HELD", "An audience can only be recorded for a held session");
        }
        var request = audienceWriter.resolve(sessionId, references);
        return sessionMapper.toSessionDetail(sessionStore.save(audienceWriter.record(session, request)));
    }

    /** The held sessions the caller was recorded present at, newest first, in one community or across all of them. */
    @Transactional(readOnly = true)
    public Page<AttendedSessionView> attendedByMe(String communitySlug, Pageable pageable) {

        var organizationId = organizationContext.organizationId();
        var communityId = communitySlug == null ? null : communityAccess.communityIdForSlug(communitySlug);
        var query = AttendedSessionsQuery.builder().organizationId(organizationId).userId(currentUser.userId())
                .communityId(communityId).offset(Math.toIntExact(pageable.getOffset())).limit(pageable.getPageSize())
                .build();
        var communities = new HashMap<Long, CommunityIdentity>();
        var rows = audienceStore.attended(query).stream().map(row -> {
            var community = communities.computeIfAbsent(row.communityId(),
                    id -> communityAccess.communityIdentity(organizationId, id));
            return new AttendedSessionView(row.sessionId(), community.slug(), community.name(), row.title(),
                    row.scheduledAt());
        }).toList();
        return new PageImpl<>(rows, pageable, audienceStore.countAttended(query));
    }
}
