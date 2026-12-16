package com.twobingo.exceptions;

import com.twobingo.dto.ApiError;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns the exceptions of the REST API into a JSON body { "code": "E###-name", "message": "..." }.
 * The HTTP status comes from the {@link ErrorCode}.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(TwobingoException.class)
    public ResponseEntity<ApiError> handleTwobingoException(TwobingoException ex) {
        ErrorCode errorCode = ex.getErrorCode();
        logger.warn("{} ({}): {}", errorCode.getCode(), errorCode.getStatus().value(), ex.getMessage());
        return ResponseEntity.status(errorCode.getStatus())
                .body(new ApiError(errorCode.getCode(), ex.getMessage()));
    }

    /** Any other error is a bug: the client receives a generic message, the details stay in the log. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpectedException(Exception ex) {
        logger.error("Unexpected error", ex);
        return ResponseEntity.status(ErrorCode.INTERNAL_ERROR.getStatus()).body(ApiError.of(ErrorCode.INTERNAL_ERROR));
    }

    /** Errors found by Spring MVC (bad JSON, missing header...): keep the Spring status, add a code. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, @Nullable Object body, HttpHeaders headers,
            HttpStatusCode statusCode, WebRequest request) {
        ErrorCode errorCode = statusCode.is4xxClientError() ? ErrorCode.INVALID_REQUEST : ErrorCode.INTERNAL_ERROR;
        logger.warn("{} ({}): {}", errorCode.getCode(), statusCode.value(), ex.getMessage());
        return ResponseEntity.status(statusCode).headers(headers).body(ApiError.of(errorCode));
    }
}
