package com.twobingo.db;

import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * TB-14: the changelog hashes the passwords that the first versions saved in plain text,
 * and does not change the passwords that are already hashed.
 */
class HashPlainTextPasswordsTest {

    private static final String CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final String URL = "jdbc:h2:mem:plain-passwords-db;DB_CLOSE_DELAY=-1";

    @Test
    void isBcryptHash_recognizesOnlyBcryptHashes() {
        assertThat(HashPlainTextPasswords.isBcryptHash(new BCryptPasswordEncoder().encode("secret"))).isTrue();
        assertThat(HashPlainTextPasswords.isBcryptHash("secret")).isFalse();
        assertThat(HashPlainTextPasswords.isBcryptHash("$2a$10$tooShort")).isFalse();
        assertThat(HashPlainTextPasswords.isBcryptHash(null)).isFalse();
    }

    @Test
    void changelog_hashesPlainTextPasswords_andKeepsExistingHashes() throws Exception {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String existingHash = encoder.encode("bobSecret");

        // Liquibase closes its connection at the end: the checks use a second one
        Connection connection = DriverManager.getConnection(URL, "sa", "");
        try (Statement sql = connection.createStatement()) {
            // users table of the first versions, before Liquibase
            sql.execute("CREATE TABLE useraccount (id BIGINT AUTO_INCREMENT PRIMARY KEY, username VARCHAR(255) NOT NULL,"
                    + " avatar_image_path VARCHAR(1000), password VARCHAR(255) NOT NULL, created_at TIMESTAMP,"
                    + " connection_token VARCHAR(255))");
            sql.execute("INSERT INTO useraccount (id, username, password) VALUES (1, 'alice', 'aliceSecret'),"
                    + " (2, 'bob', '" + existingHash + "')");
        }

        Database database = DatabaseFactory.getInstance()
                .findCorrectDatabaseImplementation(new JdbcConnection(connection));
        try (Liquibase liquibase = new Liquibase(CHANGELOG, new ClassLoaderResourceAccessor(), database)) {
            liquibase.update("");
        }

        try (Connection check = DriverManager.getConnection(URL, "sa", "")) {
            Map<String, String> passwordByUser = new HashMap<>();
            try (Statement sql = check.createStatement();
                    ResultSet rows = sql.executeQuery("SELECT username, password FROM useraccount")) {
                while (rows.next()) {
                    passwordByUser.put(rows.getString("username"), rows.getString("password"));
                }
            }
            String alicePassword = passwordByUser.get("alice");
            assertThat(alicePassword).isNotEqualTo("aliceSecret");
            assertThat(encoder.matches("aliceSecret", alicePassword)).as("alice can still log in").isTrue();
            assertThat(passwordByUser.get("bob")).as("an existing hash is not hashed again").isEqualTo(existingHash);

            // TB-15: the column of the last login date is created
            try (ResultSet columns = check.getMetaData().getColumns(null, null, "USERACCOUNT", "LAST_LOGIN_AT")) {
                assertThat(columns.next()).as("last_login_at column exists").isTrue();
            }
        }
    }
}
