package com.twobingo.exceptions;

/**
 * Thrown when a request conflicts with the current data
 * (e.g. a pseudo already used in the grid).
 */
public class ConflictException extends TwobingoException {
    public ConflictException(ErrorCode errorCode) {
        super(errorCode);
    }

    public ConflictException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
