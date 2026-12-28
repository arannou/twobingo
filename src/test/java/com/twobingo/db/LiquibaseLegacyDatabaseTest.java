package com.twobingo.db;

import com.twobingo.model.TokenHasher;
import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the changelog on a database created by Hibernate before Liquibase, with the old
 * participation.is_approved column (decision 2026-12-14: drop it after the status backfill).
 */
class LiquibaseLegacyDatabaseTest {

    private static final String CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final String URL = "jdbc:h2:mem:legacy-db;DB_CLOSE_DELAY=-1";

    @Test
    void legacyDatabase_statusIsCopiedFromIsApproved_thenColumnIsDropped() throws Exception {
        // Liquibase closes its connection at the end: the checks use a second one
        Connection connection = DriverManager.getConnection(URL, "sa", "");
        try (Statement sql = connection.createStatement()) {
            // schema created by Hibernate before TB-07
            sql.execute("CREATE TABLE useraccount (id BIGINT AUTO_INCREMENT PRIMARY KEY, username VARCHAR(255) NOT NULL,"
                    + " avatar_image_path VARCHAR(1000), password VARCHAR(255) NOT NULL, created_at TIMESTAMP,"
                    + " connection_token VARCHAR(255))");
            sql.execute("CREATE TABLE grid (id BIGINT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(255) NOT NULL,"
                    + " description VARCHAR(1000), size INTEGER NOT NULL, theme VARCHAR(100), color VARCHAR(50),"
                    + " is_archived BOOLEAN, created_at TIMESTAMP, user_id BIGINT REFERENCES useraccount(id))");
            sql.execute("CREATE TABLE cell (id BIGINT AUTO_INCREMENT PRIMARY KEY, grid_id BIGINT REFERENCES grid(id),"
                    + " content VARCHAR(1000), is_checked BOOLEAN, created_at TIMESTAMP, position INTEGER)");
            sql.execute("CREATE TABLE participation (id BIGINT AUTO_INCREMENT PRIMARY KEY,"
                    + " grid_id BIGINT REFERENCES grid(id), user_id BIGINT REFERENCES useraccount(id),"
                    + " pseudo VARCHAR(100), created_at TIMESTAMP, is_approved BOOLEAN NOT NULL)");
            sql.execute("INSERT INTO useraccount (id, username, password, connection_token)"
                    + " VALUES (1, 'alice', 'x', 'alice-token'), (2, 'bob', 'x', NULL)");
            sql.execute("INSERT INTO grid (id, name, size, user_id) VALUES (1, 'old grid', 3, 1)");
            sql.execute("INSERT INTO participation (id, grid_id, user_id, pseudo, is_approved)"
                    + " VALUES (1, 1, 1, 'Alice', TRUE), (2, 1, 2, 'Bob', FALSE)");
            // TBBUG-013: old rows with the same pseudo in a grid, saved before the unique constraint
            sql.execute("INSERT INTO participation (id, grid_id, pseudo, is_approved)"
                    + " VALUES (3, 1, 'toto', TRUE), (4, 1, ' TOTO', TRUE)");
            // TBBUG-026: old accounts with the same username, saved before the unique constraint
            sql.execute("INSERT INTO useraccount (id, username, password) VALUES (3, 'dup', 'x'), (4, 'dup', 'x'),"
                    + " (5, 'dup', 'x'), (6, 'Dup', 'x'), (7, REPEAT('u', 255), 'x'), (12, REPEAT('u', 255), 'x')");
        }

        Database database = DatabaseFactory.getInstance()
                .findCorrectDatabaseImplementation(new JdbcConnection(connection));
        try (Liquibase liquibase = new Liquibase(CHANGELOG, new ClassLoaderResourceAccessor(), database)) {
            liquibase.update("");
        }

        try (Connection check = DriverManager.getConnection(URL, "sa", "")) {
            Map<String, String> statusByPseudo = new HashMap<>();
            try (Statement sql = check.createStatement();
                    ResultSet rows = sql.executeQuery("SELECT pseudo, status FROM participation")) {
                while (rows.next()) {
                    statusByPseudo.put(rows.getString("pseudo"), rows.getString("status"));
                }
            }
            assertThat(statusByPseudo).containsEntry("Alice", "APPROVED").containsEntry("Bob", "PENDING");

            // TBBUG-013: the oldest duplicate keeps the plain key, the other one gets "<key>#<id>"
            Map<Long, String> keyById = new HashMap<>();
            try (Statement sql = check.createStatement();
                    ResultSet rows = sql.executeQuery("SELECT id, pseudo_key FROM participation")) {
                while (rows.next()) {
                    keyById.put(rows.getLong("id"), rows.getString("pseudo_key"));
                }
            }
            assertThat(keyById).containsEntry(1L, "alice").containsEntry(3L, "toto").containsEntry(4L, "toto#4");

            // TBBUG-026: the oldest account keeps its username, the others get "<username>#<id>"
            Map<Long, String> usernameById = new HashMap<>();
            try (Statement sql = check.createStatement();
                    ResultSet rows = sql.executeQuery("SELECT id, username FROM useraccount")) {
                while (rows.next()) {
                    usernameById.put(rows.getLong("id"), rows.getString("username"));
                }
            }
            assertThat(usernameById).containsOnly(Map.entry(1L, "alice"), Map.entry(2L, "bob"),
                    Map.entry(3L, "dup"), Map.entry(4L, "dup#4"), Map.entry(5L, "dup#5"), Map.entry(6L, "Dup"),
                    Map.entry(7L, "u".repeat(255)), Map.entry(12L, "u".repeat(252) + "#12"));

            // TB-24: an open session stays open, only the hash of its token is saved
            try (Statement sql = check.createStatement();
                    ResultSet rows = sql.executeQuery("SELECT connection_token_hash, connection_token_used_at"
                            + " FROM useraccount ORDER BY id")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isEqualTo(TokenHasher.hash("alice-token"));
                assertThat(rows.getTimestamp(2)).isNotNull();
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isNull();
                assertThat(rows.getTimestamp(2)).isNull();
            }

            // TB-20: the old grids keep the fixed order
            try (Statement sql = check.createStatement();
                    ResultSet rows = sql.executeQuery("SELECT cell_order FROM grid")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isEqualTo("FIXED");
            }

            // TB-16: the 12 months of the old grids start at the migration, and no old account is an admin
            try (Statement sql = check.createStatement();
                    ResultSet rows = sql.executeQuery("SELECT last_activity_at, (SELECT COUNT(*) FROM useraccount"
                            + " WHERE is_admin) FROM grid")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getTimestamp(1)).isNotNull();
                assertThat(rows.getInt(2)).isZero();
            }

            try (ResultSet columns = check.getMetaData().getColumns(null, null, "PARTICIPATION", "IS_APPROVED")) {
                assertThat(columns.next()).as("is_approved column is dropped").isFalse();
            }
        }
    }
}
