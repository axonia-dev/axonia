package dev.axonia.events.adapter.out.persistence;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

interface AudienceRepository extends CrudRepository<AudienceEntity, Long> {

    @Query("SELECT user_id FROM session_audience WHERE organization_id = :organizationId AND session_id = :sessionId "
            + "ORDER BY user_id")
    List<String> findUserIds(@Param("organizationId") String organizationId, @Param("sessionId") Long sessionId);

    @Modifying
    @Query("DELETE FROM session_audience WHERE organization_id = :organizationId AND session_id = :sessionId "
            + "AND user_id IN (:userIds)")
    void deleteUserIds(@Param("organizationId") String organizationId, @Param("sessionId") Long sessionId,
            @Param("userIds") Collection<String> userIds);
}
