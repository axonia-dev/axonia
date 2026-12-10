package dev.axonia.communication.adapter.out.privacy;

import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.communication.api.OutboundMessage;
import dev.axonia.shared.api.personaldata.ErasureCounts;
import dev.axonia.shared.api.personaldata.MemberDataEraser;
import dev.axonia.shared.api.personaldata.MemberErasure;
import lombok.RequiredArgsConstructor;

/**
 * A member's preference row and their deliveries exist only to describe that one person's relationship with the spine,
 * so both go with them outright rather than being anonymised. The message they point at does not: it is equally the
 * record of what every other recipient received, so it survives its erased recipient and is removed only once nothing
 * references it at all. A message about the member, naming them under {@link OutboundMessage#ABOUT_USER_FACT}, goes for
 * every recipient: it exists only to say something about the person being erased.
 */
@Component
@RequiredArgsConstructor
public class CommunicationMemberDataEraser implements MemberDataEraser {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    @Transactional
    public ErasureCounts erase(MemberErasure erasure) {

        var params = Map.of("org", erasure.organizationId(), "user", erasure.userId(), "aboutFact",
                OutboundMessage.ABOUT_USER_FACT);
        var cleared = jdbc.update(
                "UPDATE communication_delivery SET requested_by = NULL WHERE organization_id = :org AND requested_by = :user",
                params);
        var deleted = jdbc.update(
                "DELETE FROM communication_preference WHERE organization_id = :org AND user_id = :user", params);
        deleted += jdbc.update("DELETE FROM communication_delivery WHERE organization_id = :org AND user_id = :user",
                params);
        deleted += jdbc.update("""
                DELETE FROM communication_delivery d
                 USING communication_message m
                 WHERE m.id = d.message_id
                   AND m.organization_id = :org
                   AND m.facts->>:aboutFact = :user
                """, params);
        deleted += jdbc.update("""
                DELETE FROM communication_message m
                 WHERE m.organization_id = :org
                   AND NOT EXISTS (SELECT 1 FROM communication_delivery d WHERE d.message_id = m.id)
                """, params);
        return new ErasureCounts(deleted, cleared, 0, 0);
    }
}
