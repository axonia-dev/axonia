package dev.axonia.events.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

@Getter
@Builder(toBuilder = true)
@ToString
public class SessionRecord {

    private Long id;
    private String organizationId;
    private Long seriesId;
    private Long communityId;
    private String status;
    private Instant scheduledAt;
    private boolean hasTime;

    /**
     * A one-off's own clock, in the zone it was typed in. Null for a session of a series, which reads its series' zone:
     * one occurrence must never disagree with the rhythm it belongs to about what time it is.
     */
    private String timeZone;
    private LocalDate occurrenceDate;
    private String title;
    private Integer durationMinutes;
    private String facilitatorUserId;
    private String notes;
    private String recordingUrl;
    private String location;
    private String joinUrl;
    private String joiningDetails;
    private Instant closedAt;
    private Instant wrapUpReleaseAt;
    private Instant upcomingReleaseAt;

    /** Present people no account could be matched to; null until an audience is recorded. */
    private Integer guestCount;

    /** When the audience was last recorded, even as empty; null means it never was. */
    private Instant audienceRecordedAt;
    private List<SectionRecord> sections;
    private Instant createdAt;
    private Instant updatedAt;
    private Long version;
}
