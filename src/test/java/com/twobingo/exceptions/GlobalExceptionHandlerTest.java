package com.twobingo.exceptions;

import com.twobingo.dto.ApiError;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void businessException_givesTheStatusAndTheCodeOfItsErrorCode() {
        ResponseEntity<ApiError> response = handler.handleTwobingoException(new ConflictException(ErrorCode.PSEUDO_USED));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isEqualTo(new ApiError("E005-pseudo-used", ErrorCode.PSEUDO_USED.getMessage()));
    }

    @Test
    void businessException_keepsItsOwnMessage() {
        ResponseEntity<ApiError> response = handler.handleTwobingoException(
                new ValidationException(ErrorCode.PSEUDO_TOO_LONG, "Pseudo cannot be longer than 100 characters"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().code()).isEqualTo("E006-pseudo-too-long");
        assertThat(response.getBody().message()).isEqualTo("Pseudo cannot be longer than 100 characters");
    }

    @Test
    void unexpectedException_isAnInternalErrorWithoutDetails() {
        ResponseEntity<ApiError> response = handler.handleUnexpectedException(new IllegalStateException("secret detail"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isEqualTo(ApiError.of(ErrorCode.INTERNAL_ERROR));
    }
}
