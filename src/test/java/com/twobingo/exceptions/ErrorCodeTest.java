package com.twobingo.exceptions;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class ErrorCodeTest {

    @Test
    void codesAreUniqueAndFollowTheFormat() {
        Set<String> codes = Arrays.stream(ErrorCode.values()).map(ErrorCode::getCode).collect(Collectors.toSet());
        Set<String> numbers = codes.stream().map(code -> code.substring(0, 4)).collect(Collectors.toSet());

        assertThat(codes).hasSize(ErrorCode.values().length);
        assertThat(numbers).hasSize(ErrorCode.values().length);
        assertThat(codes).allMatch(code -> code.matches("E\\d{3}-[a-z0-9]+(-[a-z0-9]+)*"));
    }

    @Test
    void everyCodeHasAStatusAndAMessage() {
        for (ErrorCode errorCode : ErrorCode.values()) {
            assertThat(errorCode.getStatus()).isNotNull();
            assertThat(errorCode.getMessage()).isNotBlank();
        }
    }

    @Test
    void exceptionUsesTheDefaultMessageOfItsCode() {
        ConflictException exception = new ConflictException(ErrorCode.PSEUDO_USED);

        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.PSEUDO_USED);
        assertThat(exception.getMessage()).isEqualTo(ErrorCode.PSEUDO_USED.getMessage());
        assertThat(ErrorCode.PSEUDO_USED.getCode()).isEqualTo("E005-pseudo-used");
    }
}
