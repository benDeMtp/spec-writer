package fr.kawamind.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Migration V38 (026, data-model) : texte complet du ticket repris tel quel. */
class MigrationV38IT {

    private static final String AT = "'2026-11-30T09:00:00Z'";

    @TempDir
    Path dir;

    @Test
    void leTexteDuTicketEstNulPourUnLienExistantEtBorne() throws SQLException {
        String url = "jdbc:sqlite:" + dir.resolve("spec-writer.db") + "?foreign_keys=true";
        Flyway.configure().dataSource(url, null, null).locations("classpath:db/migration").target("37").load()
                .migrate();
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.executeUpdate("insert into project (id, name, name_key, created_at, updated_at)"
                    + " values ('p1', 'Aurora', 'aurora', " + AT + ", " + AT + ")");
            s.executeUpdate("insert into session (id, project_id, name, need, language, origin, state, created_at,"
                    + " updated_at) values ('s1', 'p1', 'Rdv', 'Besoin', 'FR', 'JIRA_IMPORT', 'GENERATED', " + AT
                    + ", " + AT + ")");
            s.executeUpdate("insert into linked_jira_ticket (session_id, issue_key, issue_url, linked_version_number,"
                    + " created_or_imported_at, sync_state) values ('s1', 'AUR-1', 'u', 1, " + AT + ", 'IN_SYNC')");
        }
        Flyway.configure().dataSource(url, null, null).locations("classpath:db/migration").load().migrate();
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            try (ResultSet r = s.executeQuery("select imported_text from linked_jira_ticket where session_id = 's1'")) {
                assertThat(r.next()).isTrue();
                assertThat(r.getString(1)).isNull();
            }
            s.executeUpdate("update linked_jira_ticket set imported_text = '" + "a".repeat(100_000) + "'");
            assertThatThrownBy(() -> s.executeUpdate(
                    "update linked_jira_ticket set imported_text = '" + "a".repeat(100_001) + "'"))
                    .isInstanceOf(SQLException.class);
        }
    }
}
