package com.twobingo.exceptions;

/**
 * Thrown when the data sent by the client is not valid.
 */
public class ValidationException extends TwobingoException {
    public ValidationException(ErrorCode errorCode) {
        super(errorCode);
    }

    public ValidationException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
