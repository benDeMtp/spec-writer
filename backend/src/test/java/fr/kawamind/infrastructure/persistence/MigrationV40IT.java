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

/** Migration V40 (029, data-model.md) : feature d'une story, page lue, fiabilité « Feature ». */
class MigrationV40IT {

    private static final String AT = "'2026-12-02T09:00:00Z'";

    @TempDir
    Path dir;

    @Test
    void lesFiabilitesSurviventEtLaFeatureSuitLaStory() throws SQLException {
        String url = "jdbc:sqlite:" + dir.resolve("spec-writer.db") + "?foreign_keys=true";
        Flyway.configure().dataSource(url, null, null).locations("classpath:db/migration").target("39").load()
                .migrate();
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.executeUpdate("insert into project (id, name, name_key, created_at, updated_at)"
                    + " values ('p1', 'Aurora', 'aurora', " + AT + ", " + AT + ")");
            s.executeUpdate("insert into session (id, project_id, name, need, language, origin, state, created_at,"
                    + " updated_at) values ('s1', 'p1', 'Rdv', 'Besoin', 'FR', 'JIRA_IMPORT', 'GENERATED', " + AT
                    + ", " + AT + ")");
            s.executeUpdate("insert into project_source_reliability (project_id, origin, level)"
                    + " values ('p1', 'CONFLUENCE', 'TO_CONFIRM')");
        }
        Flyway.configure().dataSource(url, null, null).locations("classpath:db/migration").load().migrate();
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            c.createStatement().execute("pragma foreign_keys = on");
            try (ResultSet r = s.executeQuery("select level from project_source_reliability where origin = 'CONFLUENCE'")) {
                assertThat(r.next()).isTrue();
                assertThat(r.getString(1)).isEqualTo("TO_CONFIRM");
            }
            s.executeUpdate("insert into project_source_reliability (project_id, origin, level)"
                    + " values ('p1', 'FEATURE', 'INTERPRETATION')");
            s.executeUpdate("insert into story_feature (session_id, mode, state, page_id, page_title, checked_at)"
                    + " values ('s1', 'AUTO', 'FOUND', '123456', 'Feature', " + AT + ")");
            assertThatThrownBy(() -> s.executeUpdate("update story_feature set page_id = '12a'"))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> s.executeUpdate("update story_feature set reason = 'AUTRE'"))
                    .isInstanceOf(SQLException.class);
            s.executeUpdate("insert into feature_page (project_id, page_id, title, version, sections, read_at,"
                    + " verified_at) values ('p1', '123456', 'Feature', 3, '[]', " + AT + ", " + AT + ")");
            s.executeUpdate("delete from session where id = 's1'");
            try (ResultSet r = s.executeQuery("select count(*) from story_feature")) {
                r.next();
                assertThat(r.getInt(1)).isZero();
            }
        }
    }
}
