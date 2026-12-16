package com.twobingo.exceptions;

/**
 * Thrown when the requested data (grid, cell, participation...) does not exist.
 */
public class NotFoundException extends TwobingoException {
    public NotFoundException(ErrorCode errorCode) {
        super(errorCode);
    }

    public NotFoundException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
