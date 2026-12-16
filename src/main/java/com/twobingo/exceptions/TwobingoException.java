package com.twobingo.exceptions;

/**
 * Parent of the business exceptions. Each one carries an {@link ErrorCode}, which gives the HTTP status
 * and the code sent to the client by the {@link GlobalExceptionHandler}.
 */
public abstract class TwobingoException extends Exception {

    private final ErrorCode errorCode;

    protected TwobingoException(ErrorCode errorCode) {
        this(errorCode, errorCode.getMessage());
    }

    protected TwobingoException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
