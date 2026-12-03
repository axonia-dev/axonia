package dev.axonia.access.adapter.out.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CoreJdbcTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Flyway already ran the migration at container start, so each test seeds an Owner founded before {@code health:read}
 * existed and replays the script off the classpath.
 */
class OwnerHealthReadPermissionBackfillMigrationTest extends CoreJdbcTestSupport {

    private static final String MIGRATION = "db/migration/V149__backfill_owner_health_read_permission.sql";
    private static final String HEALTH_READ = "health:read";

    @Autowired
    private RoleRepository roles;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Test
    void anEnterpriseOwnerGainsHealthRead() throws IOException {

        // given
        seedOrganization("health-enterprise", "ENTERPRISE");
        var owner = roles.save(RoleEntity.builder().organizationId("health-enterprise").name("Owner").system(true)
                .slug("owner").permissions(permissionSet("member:read")).build());

        // when
        runMigration();

        // then
        assertThat(permissionsOf(owner.getId())).containsExactlyInAnyOrder("member:read", HEALTH_READ);
    }

    @Test
    void aHubOwnerDoesNotGainHealthRead() throws IOException {

        // given
        seedOrganization("health-hub", "HUB");
        var owner = roles.save(RoleEntity.builder().organizationId("health-hub").name("Owner").system(true)
                .slug("owner").permissions(permissionSet("member:read")).build());

        // when
        runMigration();

        // then
        assertThat(permissionsOf(owner.getId())).containsExactly("member:read");
    }

    @Test
    void aCustomRoleIsLeftAlone() throws IOException {

        // given
        seedOrganization("health-custom", "ENTERPRISE");
        var custom = roles.save(RoleEntity.builder().organizationId("health-custom").name("Managers").system(false)
                .permissions(permissionSet("member:read")).build());

        // when
        runMigration();

        // then
        assertThat(permissionsOf(custom.getId())).containsExactly("member:read");
    }

    @Test
    void anOwnerAlreadyHoldingItKeepsOneRow() throws IOException {

        // given
        seedOrganization("health-held", "ENTERPRISE");
        var owner = roles.save(RoleEntity.builder().organizationId("health-held").name("Owner").system(true)
                .slug("owner").permissions(permissionSet(HEALTH_READ)).build());

        // when
        runMigration();
        runMigration();

        // then
        assertThat(rowsOf(owner.getId())).containsExactly(HEALTH_READ);
    }

    private Set<RolePermissionEntity> permissionSet(String... codes) {

        return Arrays.stream(codes).map(code -> RolePermissionEntity.builder().permission(code).build())
                .collect(Collectors.toSet());
    }

    private Set<String> permissionsOf(Long roleId) {

        return roles.findById(roleId).orElseThrow().getPermissions().stream().map(RolePermissionEntity::getPermission)
                .collect(Collectors.toSet());
    }

    private List<String> rowsOf(Long roleId) {

        return jdbc.queryForList("SELECT permission FROM role_permission WHERE role_id = :roleId",
                Map.of("roleId", roleId), String.class);
    }

    private void seedOrganization(String id, String kind) {

        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at)"
                + " VALUES (:id, :name, :kind, now(), now())", Map.of("id", id, "name", id, "kind", kind));
    }

    private void runMigration() throws IOException {

        jdbc.getJdbcTemplate().execute(new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8));
    }
}
