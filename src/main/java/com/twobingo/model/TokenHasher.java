package com.twobingo.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Hashes the connection tokens and the guest tokens (TB-24). The database only has the hashes, so a copy of the
 * database does not give access to the sessions.
 * SHA-256 without salt is enough here, unlike for a password: a token is a random UUID, nobody can guess it, and the
 * same token must always give the same hash to find its row.
 */
public final class TokenHasher {

    private TokenHasher() {
    }

    /** The SHA-256 hash in lower case hexadecimal (64 characters); null for a null token. */
    public static String hash(String token) {
        if (token == null) {
            return null;
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by the Java platform", e);
        }
    }
}
