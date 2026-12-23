package com.twobingo.exceptions;

/**
 * Thrown when a client made too many attempts and must wait (TB-24).
 */
public class TooManyRequestsException extends TwobingoException {
    public TooManyRequestsException(ErrorCode errorCode) {
        super(errorCode);
    }
}
