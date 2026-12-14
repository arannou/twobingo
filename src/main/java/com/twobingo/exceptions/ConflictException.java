package com.twobingo.exceptions;

/**
 * Thrown when a request conflicts with the current data
 * (e.g. a pseudo already used in the grid).
 */
public class ConflictException extends Exception {
    public ConflictException(String message) {
        super(message);
    }
}
