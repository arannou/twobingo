package com.twobingo.exceptions;

/**
 * Thrown when an authenticated user is not allowed to perform an action
 * (e.g. a non-creator trying to change grid settings).
 */
public class ForbiddenException extends Exception {
    public ForbiddenException(String message) {
        super(message);
    }
}
