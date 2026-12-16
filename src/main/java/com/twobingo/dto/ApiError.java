package com.twobingo.dto;

import com.twobingo.exceptions.ErrorCode;

/**
 * Body of an error response: a stable code that the frontend translates, and an English message.
 * Example: { "code": "E005-pseudo-used", "message": "This pseudo is already used in this grid, ..." }
 */
public record ApiError(String code, String message) {

    public static ApiError of(ErrorCode errorCode) {
        return new ApiError(errorCode.getCode(), errorCode.getMessage());
    }
}
