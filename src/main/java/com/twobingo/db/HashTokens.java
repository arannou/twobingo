package com.twobingo.db;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.twobingo.model.TokenHasher;

import liquibase.change.custom.CustomTaskChange;
import liquibase.database.Database;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.CustomChangeException;
import liquibase.exception.DatabaseException;
import liquibase.exception.SetupException;
import liquibase.exception.ValidationErrors;
import liquibase.resource.ResourceAccessor;

/**
 * Liquibase change (TB-24): replaces the plain text connection tokens and guest tokens by their hash.
 * The browsers keep their token, so the existing sessions and guest games still work.
 */
public class HashTokens implements CustomTaskChange {

    private static final Logger logger = LoggerFactory.getLogger(HashTokens.class);

    private int hashedCount;

    @Override
    public void execute(Database database) throws CustomChangeException {
        JdbcConnection connection = (JdbcConnection) database.getConnection();
        try {
            hashedCount = hashColumn(connection, "useraccount", "connection_token_hash")
                    + hashColumn(connection, "participation", "guest_token_hash");
            // never log the tokens, only how many were hashed
            logger.info("{} token(s) hashed", hashedCount);
        } catch (SQLException | DatabaseException e) {
            throw new CustomChangeException("Could not hash the tokens", e);
        }
    }

    /** The table and column names are constants of this class, never a user input. */
    private static int hashColumn(JdbcConnection connection, String table, String column)
            throws SQLException, DatabaseException {
        Map<Long, String> tokens = new LinkedHashMap<>();
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT id, " + column + " FROM " + table + " WHERE " + column + " IS NOT NULL");
                ResultSet rows = select.executeQuery()) {
            while (rows.next()) {
                tokens.put(rows.getLong(1), rows.getString(2));
            }
        }
        try (PreparedStatement update = connection.prepareStatement(
                "UPDATE " + table + " SET " + column + " = ? WHERE id = ?")) {
            for (Map.Entry<Long, String> entry : tokens.entrySet()) {
                update.setString(1, TokenHasher.hash(entry.getValue()));
                update.setLong(2, entry.getKey());
                update.executeUpdate();
            }
        }
        return tokens.size();
    }

    @Override
    public String getConfirmationMessage() {
        return hashedCount + " token(s) hashed";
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
