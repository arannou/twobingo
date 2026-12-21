package com.twobingo.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/**
 * The frontend origins that can call the REST API and open a socket (TB-19).
 * Set with the property {@code twobingo.cors.allowed-origins} (environment variable
 * {@code TWOBINGO_CORS_ALLOWED_ORIGINS}): a comma separated list of exact origins, for example
 * {@code https://twobingo.example.com}. The wildcard {@code *} is refused.
 */
@Component
public class AllowedOrigins {

    private final List<String> origins;

    public AllowedOrigins(@Value("${twobingo.cors.allowed-origins}") String allowedOrigins) {
        this.origins = parse(allowedOrigins);
    }

    /** Split the comma separated list, trim the values and remove a trailing slash. */
    static List<String> parse(String allowedOrigins) {
        if (allowedOrigins == null || allowedOrigins.isBlank()) {
            throw new IllegalStateException("twobingo.cors.allowed-origins must contain at least one origin");
        }
        List<String> result = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .map(origin -> origin.endsWith("/") ? origin.substring(0, origin.length() - 1) : origin)
                .toList();
        if (result.isEmpty()) {
            throw new IllegalStateException("twobingo.cors.allowed-origins must contain at least one origin");
        }
        if (result.stream().anyMatch(origin -> origin.contains("*"))) {
            throw new IllegalStateException("twobingo.cors.allowed-origins cannot contain a wildcard (*)");
        }
        return result;
    }

    public List<String> getOrigins() {
        return origins;
    }

    /**
     * True if a request with this {@code Origin} header can be accepted.
     * A request without an {@code Origin} header is not sent by a browser page of another site
     * (browsers always send it for cross-origin requests and WebSockets), so it is accepted.
     */
    public boolean isAllowed(String origin) {
        if (origin == null || origin.isBlank()) {
            return true;
        }
        return origins.contains(origin.trim());
    }
}
