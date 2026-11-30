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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Migration V37 (025, data-model) : explorations gardées, qualifications locales, modèle d'exploration. */
class MigrationV37IT {

    private static final String AT = "'2026-11-27T09:00:00Z'";
    private static final String H = "'" + "a".repeat(64) + "'";

    @TempDir
    Path dir;

    String url;

    @BeforeEach
    void baseV37() throws SQLException {
        url = "jdbc:sqlite:" + dir.resolve("spec-writer.db") + "?foreign_keys=true";
        Flyway.configure().dataSource(url, null, null).locations("classpath:db/migration").target("37").load()
                .migrate();
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.executeUpdate("insert into project (id, name, name_key, created_at, updated_at)"
                    + " values ('p1', 'Aurora', 'aurora', " + AT + ", " + AT + ")");
        }
    }

    static String exploration(String id, String ref, String model) {
        return "insert into document_exploration (id, project_id, document_ref, content_hash, request_hash, model,"
                + " prompt_fingerprint, passages, discarded, corrected_anchors, overflow, created_at) values ('" + id
                + "', 'p1', '" + ref + "', " + H + ", " + H + ", '" + model + "', " + H + ", '[]', 0, 0, 0, " + AT + ")";
    }

    @Test
    void lExplorationEstUniqueParCleEtSupprimeeAvecLeProjet() throws SQLException {
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.executeUpdate(exploration("e1", "docs:s/a.docx", "m"));
            assertThatThrownBy(() -> s.executeUpdate(exploration("e2", "docs:s/a.docx", "m")))
                    .isInstanceOf(SQLException.class);
            s.executeUpdate(exploration("e3", "docs:s/a.docx", "autre"));
            assertThatThrownBy(() -> s.executeUpdate(exploration("e4", "docs:s/b.docx", "")))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> s.executeUpdate("update document_exploration set discarded = -1"))
                    .isInstanceOf(SQLException.class);
            s.executeUpdate("delete from project where id = 'p1'");
            assertThat(MigrationV36IT.count(s, "document_exploration")).isZero();
        }
    }

    @Test
    void qualificationLocaleBorneeEtModeleDExplorationNulParDefaut() throws SQLException {
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.executeUpdate("insert into model_qualification (model, fingerprint, recall, fidelity, anchors, inventions,"
                    + " cases, missed, qualified_at) values ('m', " + H + ", 0.97, 1.0, 0.9, 0, 10, '[]', " + AT + ")");
            assertThatThrownBy(() -> s.executeUpdate("update model_qualification set recall = 1.5"))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> s.executeUpdate("update model_qualification set cases = 0"))
                    .isInstanceOf(SQLException.class);
            try (ResultSet r = s.executeQuery("select exploration_model from copilot_settings")) {
                while (r.next()) {
                    assertThat(r.getString(1)).isNull();
                }
            }
        }
    }
}
