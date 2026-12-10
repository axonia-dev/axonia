package dev.axonia.communication.adapter.out.privacy;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.FootprintTestSupport;
import dev.axonia.shared.api.personaldata.Classification;
import dev.axonia.shared.api.personaldata.Disposition;
import dev.axonia.shared.api.personaldata.ExportScope;
import dev.axonia.shared.api.personaldata.ExportTreatment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Pins the {@code facts} judgement call so a future edit cannot flip it silently: declared personal content, present in
 * the member's own export, and reached through the deliveries addressed to them rather than by a {@code user_id} the
 * message does not have. {@code PersonalDataFootprintTest} only proves emitted keys are a subset of
 * {@code exportedColumns()} - it would pass whichever way this is classified - so this is the test that actually
 * exercises the decision, the same role {@code SupportDataSubjectRightsTest} plays for {@code filed_by_subject_id}.
 */
class CommunicationDataSubjectRightsTest extends FootprintTestSupport {

    private static final String ORG = "default";
    private static final String MEMBER = "member-receiving";
    private static final String STRANGER = "member-elsewhere";

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private CommunicationPersonalDataFootprint footprint;

    @Autowired
    private CommunicationPersonalDataExporter exporter;

    @Test
    void declaresFactsAsPersonalContentSoTheMembersExportCarriesIt() {

        var message = footprint.table("communication_message");

        assertThat(message.personal())
                .extracting(column -> column.column(), column -> column.classification(),
                        column -> column.disposition())
                .containsExactly(tuple("facts", Classification.PERSONAL_CONTENT, Disposition.EXPORT_ONLY),
                        tuple("subject_ref", Classification.SUBJECT, Disposition.DELETE_ROW));
        assertThat(message.exportedColumns()).contains("facts");
        assertThat(footprint.table("communication_delivery").personal())
                .extracting(column -> column.column(), column -> column.classification(),
                        column -> column.disposition())
                .containsExactly(tuple("user_id", Classification.SUBJECT, Disposition.DELETE_ROW),
                        tuple("requested_by", Classification.SUBJECT, Disposition.CLEAR));
    }

    /**
     * The three projections named exhaustively rather than by {@code contains}, because what this module withholds is
     * the whole point of the declaration and a {@code contains} assertion cannot see a column come back. Each absence
     * is a decision: {@code subject_ref} is an opaque session or quarter key, {@code template} is the name of the file
     * axonia rendered the mail from, and {@code attempts} and {@code claimed_at} record how hard the outbox worked
     * rather than anything the member was sent or read.
     */
    @Test
    void carriesWhatWasSentAndReadAndNoneOfTheOutboxPlumbingAroundIt() {

        assertThat(footprint.table("communication_preference").exportedColumns()).containsExactlyInAnyOrder("user_id",
                "message_type", "enabled", "created_at", "updated_at");
        assertThat(footprint.table("communication_message").exportedColumns()).containsExactlyInAnyOrder("facts",
                "message_type", "created_at", "updated_at");
        assertThat(footprint.table("communication_delivery").exportedColumns()).containsExactlyInAnyOrder("user_id",
                "requested_by", "status", "sent_at", "read_at", "suppressed_reason", "created_at", "updated_at");
    }

    @Test
    void exportsTheMessageFactsForEveryMemberADeliveryWasAddressedTo() {

        seedDelivery(seedMessage("session:rights-1", "rights-test-presenter"), MEMBER);

        var fragment = exporter.export(new ExportScope.OneMember(ORG, MEMBER));

        assertThat(json(fragment)).contains("rights-test-presenter");
    }

    @Test
    void exportsTheRoomPostsAMemberAskedFor() {

        var message = seedMessage("session:rights-room", "room-presenter");
        jdbc.update(
                "INSERT INTO communication_delivery (organization_id, message_id, user_id, channel, "
                        + "chat_destination_id, status, requested_by, created_at, updated_at, version) VALUES (:org, "
                        + ":message, NULL, 'CHAT', 77, 'PENDING', :user, now(), now(), 0)",
                Map.of("org", ORG, "message", message, "user", MEMBER));

        var fragment = exporter.export(new ExportScope.OneMember(ORG, MEMBER));

        assertThat(json(fragment)).contains("communication_delivery_requested").contains("requested_by")
                .contains(MEMBER);
    }

    /**
     * A subject can end with the id of the member a message is about, so it is declared a subject identifier, erased
     * with the rows naming that member and printed in no export, on the live message and on the record retention leaves
     * of it alike.
     */
    @Test
    void declaresTheSubjectAnIdentifierErasedWithItsRowAndWithheld() {

        for (var table : new String[]{"communication_message", "communication_expired_message"}) {
            assertThat(footprint.table(table).personal()).filteredOn(column -> column.column().equals("subject_ref"))
                    .extracting(column -> column.classification(), column -> column.disposition(),
                            column -> column.exportTreatment())
                    .containsExactly(tuple(Classification.SUBJECT, Disposition.DELETE_ROW, ExportTreatment.WITHHELD));
            assertThat(footprint.table(table).exportedColumns()).doesNotContain("subject_ref");
        }
    }

    @Test
    void exportsWhatWasSentToOthersAboutThisMemberButNotWhoReceivedIt() {

        var about = jdbc.queryForObject(
                "INSERT INTO communication_message (organization_id, message_type, subject_ref, template, facts, "
                        + "created_at, updated_at, version) VALUES (:org, 'open_to_questions', '7:kafka:' || :member, "
                        + "'open-to-questions', jsonb_build_object('sessionTitle', 'Member is open to questions', "
                        + "'aboutUserId', :member), now(), now(), 0) RETURNING id",
                Map.of("org", ORG, "member", MEMBER), Long.class);
        seedDelivery(about, STRANGER);

        var fragment = exporter.export(new ExportScope.OneMember(ORG, MEMBER));

        assertThat(rowsOf(fragment, "communication_message")).singleElement()
                .satisfies(row -> assertThat(String.valueOf(row.get("facts"))).contains("Member is open to questions"));
        assertThat(rowsOf(fragment, "communication_delivery")).isEmpty();
    }

    @Test
    void withholdsAMessageNobodyDeliveredToThisMember() {

        seedDelivery(seedMessage("session:rights-2", "somebody-elses-presenter"), STRANGER);

        var fragment = exporter.export(new ExportScope.OneMember(ORG, MEMBER));

        assertThat(json(fragment)).as("a message sent only to somebody else is not this member's data")
                .doesNotContain("somebody-elses-presenter");
    }

    /**
     * Layer 3 used to hold this: {@code facts} was a personal column the gate required in the whole-organization
     * fragment, and that fragment's keys come from rows actually returned. {@code EXPORT_ONLY} exempts it from that
     * check, so without this test a whole-organization branch that returned nothing would ship a tenant export with no
     * message content in it and fail nothing.
     */
    @Test
    void carriesEveryRecipientsMessageInAWholeOrganizationExport() {

        seedDelivery(seedMessage("session:rights-3", "tenant-wide-presenter"), STRANGER);

        var fragment = exporter.export(new ExportScope.WholeOrganization(ORG));

        assertThat(rowsOf(fragment, "communication_message")).hasSize(1);
        assertThat(json(fragment))
                .as("the whole tenant is the subject, so no recipient's message is somebody else's data")
                .contains("tenant-wide-presenter");
    }

    private Long seedMessage(String subjectRef, String presenterName) {

        return jdbc.queryForObject(
                "INSERT INTO communication_message (organization_id, message_type, subject_ref, template, facts, "
                        + "created_at, updated_at, version) VALUES (:org, 'session_wrap_up', :subject, "
                        + "'session-template', jsonb_build_object('presenterName', :presenter), now(), now(), 0) "
                        + "RETURNING id",
                Map.of("org", ORG, "subject", subjectRef, "presenter", presenterName), Long.class);
    }

    private void seedDelivery(Long messageId, String userId) {

        jdbc.update(
                "INSERT INTO communication_delivery (organization_id, message_id, user_id, status, created_at, "
                        + "updated_at, version) VALUES (:org, :message, :user, 'PENDING', now(), now(), 0)",
                Map.of("org", ORG, "message", messageId, "user", userId));
    }
}
