package com.twobingo.exceptions;

/**
 * Thrown when the token is missing or unknown, or when the action needs an account.
 */
public class AuthException extends TwobingoException {
    public AuthException(ErrorCode errorCode) {
        super(errorCode);
    }

    public AuthException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
