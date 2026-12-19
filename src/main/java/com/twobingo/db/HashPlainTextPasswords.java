package com.twobingo.db;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import liquibase.change.custom.CustomTaskChange;
import liquibase.database.Database;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.CustomChangeException;
import liquibase.exception.SetupException;
import liquibase.exception.ValidationErrors;
import liquibase.resource.ResourceAccessor;

/**
 * Liquibase change (TB-14): hashes with BCrypt the passwords that are still stored in plain text.
 * The first versions of the application saved the password without hashing it.
 * A password that is already a BCrypt hash is not changed, so the change can run on any database.
 */
public class HashPlainTextPasswords implements CustomTaskChange {

    private static final Logger logger = LoggerFactory.getLogger(HashPlainTextPasswords.class);

    /** A BCrypt hash, as written by {@link BCryptPasswordEncoder}: $2a$, $2b$ or $2y$, cost, 53 characters. */
    private static final Pattern BCRYPT_HASH = Pattern.compile("^\\$2[aby]?\\$\\d\\d\\$[./0-9A-Za-z]{53}$");

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private int hashedCount;

    static boolean isBcryptHash(String password) {
        return password != null && BCRYPT_HASH.matcher(password).matches();
    }

    @Override
    public void execute(Database database) throws CustomChangeException {
        JdbcConnection connection = (JdbcConnection) database.getConnection();
        try {
            Map<Long, String> plainTextPasswords = new LinkedHashMap<>();
            try (PreparedStatement select = connection.prepareStatement("SELECT id, password FROM useraccount");
                    ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    String password = rows.getString("password");
                    if (password != null && !isBcryptHash(password)) {
                        plainTextPasswords.put(rows.getLong("id"), password);
                    }
                }
            }
            try (PreparedStatement update = connection
                    .prepareStatement("UPDATE useraccount SET password = ? WHERE id = ?")) {
                for (Map.Entry<Long, String> entry : plainTextPasswords.entrySet()) {
                    update.setString(1, passwordEncoder.encode(entry.getValue()));
                    update.setLong(2, entry.getKey());
                    update.executeUpdate();
                }
            }
            hashedCount = plainTextPasswords.size();
            // never log the passwords, only how many were hashed
            logger.info("{} plain text password(s) hashed", hashedCount);
        } catch (SQLException | liquibase.exception.DatabaseException e) {
            throw new CustomChangeException("Could not hash the plain text passwords", e);
        }
    }

    @Override
    public String getConfirmationMessage() {
        return hashedCount + " plain text password(s) hashed";
    }

    @Override
    public void setUp() throws SetupException {
        // nothing to set up
    }

    @Override
    public void setFileOpener(ResourceAccessor resourceAccessor) {
        // no file is read
    }

    @Override
    public ValidationErrors validate(Database database) {
        return new ValidationErrors();
    }
}
