package com.twobingo.exceptions;

import org.springframework.http.HttpStatus;

/**
 * Codes of the errors sent to the clients. The frontend translates them (see docs/technical/error-codes.md).
 * A code has the format "E###-kebab-name" and never changes once it is used by the frontend.
 */
public enum ErrorCode {
    INTERNAL_ERROR("E000-internal-error", HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong on the server"),
    INVALID_TOKEN("E001-invalid-token", HttpStatus.UNAUTHORIZED, "Invalid token"),
    ACCOUNT_REQUIRED("E002-account-required", HttpStatus.UNAUTHORIZED, "This action needs an account"),
    INVALID_CREDENTIALS("E003-invalid-credentials", HttpStatus.UNAUTHORIZED, "Invalid username or password"),
    PSEUDO_REQUIRED("E004-pseudo-required", HttpStatus.BAD_REQUEST, "Pseudo is required"),
    PSEUDO_USED("E005-pseudo-used", HttpStatus.CONFLICT,
            "This pseudo is already used in this grid, please choose another one"),
    PSEUDO_TOO_LONG("E006-pseudo-too-long", HttpStatus.BAD_REQUEST, "Pseudo is too long"),
    USERNAME_REQUIRED("E007-username-required", HttpStatus.BAD_REQUEST, "Username is required"),
    PASSWORD_REQUIRED("E008-password-required", HttpStatus.BAD_REQUEST, "Password is required"),
    USERNAME_USED("E009-username-used", HttpStatus.BAD_REQUEST, "A user already exists with this username"),
    GRID_NOT_FOUND("E010-grid-not-found", HttpStatus.NOT_FOUND, "Grid not found"),
    CELL_NOT_FOUND("E011-cell-not-found", HttpStatus.NOT_FOUND, "Cell not found"),
    PARTICIPATION_NOT_FOUND("E012-participation-not-found", HttpStatus.NOT_FOUND, "Participation not found"),
    INVITATION_NOT_FOUND("E013-invitation-not-found", HttpStatus.NOT_FOUND, "No grid found for this invitation link"),
    CREATOR_ONLY("E014-creator-only", HttpStatus.FORBIDDEN, "Only the grid creator can do this action"),
    APPROVED_PARTICIPANT_ONLY("E015-approved-participant-only", HttpStatus.FORBIDDEN,
            "Only approved participants of this grid can do this action"),
    GRID_NOT_VISIBLE("E016-grid-not-visible", HttpStatus.FORBIDDEN, "You cannot see this grid"),
    GRID_ARCHIVED("E017-grid-archived", HttpStatus.FORBIDDEN, "This grid is archived and cannot be joined"),
    PLAYER_REMOVED("E018-player-removed", HttpStatus.FORBIDDEN, "You are banned from this grid"),
    GRID_READ_ONLY("E019-grid-read-only", HttpStatus.CONFLICT, "Grid is archived and read-only"),
    PARTICIPATION_NOT_PENDING("E020-participation-not-pending", HttpStatus.CONFLICT, "Participation is not pending"),
    GRID_NAME_REQUIRED("E021-grid-name-required", HttpStatus.BAD_REQUEST, "Grid name cannot be empty"),
    GRID_SIZE_INVALID("E022-grid-size-invalid", HttpStatus.BAD_REQUEST, "Grid size must be between 1 and 5"),
    CELLS_REQUIRED("E023-cells-required", HttpStatus.BAD_REQUEST, "Number of cells cannot be less than 1"),
    TOO_MANY_CELLS("E024-too-many-cells", HttpStatus.BAD_REQUEST, "Number of cells cannot exceed grid size squared"),
    CELL_CONTENT_REQUIRED("E025-cell-content-required", HttpStatus.BAD_REQUEST,
            "Total content length of all cells must be at least 1"),
    JOIN_MODE_INVALID("E026-join-mode-invalid", HttpStatus.BAD_REQUEST, "Join mode must be OPEN or APPROVAL"),
    INVALID_ID("E027-invalid-id", HttpStatus.BAD_REQUEST, "Invalid id"),
    // the status of this code is given by Spring (400, 405, 415...): bad JSON, missing header, wrong method
    INVALID_REQUEST("E028-invalid-request", HttpStatus.BAD_REQUEST, "Invalid request"),
    CREATOR_NOT_KICKABLE("E029-creator-not-kickable", HttpStatus.CONFLICT,
            "The grid creator cannot be removed from the grid"),
    PARTICIPATION_NOT_APPROVED("E030-participation-not-approved", HttpStatus.CONFLICT,
            "Only an approved participant can be removed"),
    KICK_NEEDS_APPROVAL_MODE("E031-kick-needs-approval-mode", HttpStatus.CONFLICT,
            "A player can only be kicked when the grid is in approval mode. Ban the player instead"),
    PARTICIPATION_ALREADY_BANNED("E032-participation-already-banned", HttpStatus.CONFLICT,
            "This player is already banned"),
    GRID_NOT_FULL("E033-grid-not-full", HttpStatus.CONFLICT,
            "This grid has empty cells and cannot be played until the creator fills them"),
    // TB-19: input limits
    TEXT_TOO_LONG("E034-text-too-long", HttpStatus.BAD_REQUEST, "A text is too long"),
    PASSWORD_TOO_WEAK("E035-password-too-weak", HttpStatus.BAD_REQUEST,
            "Password must have at least 8 characters, and cannot be a common password or the username"),
    PASSWORD_TOO_LONG("E036-password-too-long", HttpStatus.BAD_REQUEST, "Password is too long"),
    // TB-24: limits of attempts, see AttemptLimitService
    TOO_MANY_LOGIN_ATTEMPTS("E037-too-many-login-attempts", HttpStatus.TOO_MANY_REQUESTS,
            "Too many failed logins, please try again in 15 minutes"),
    TOO_MANY_REGISTER_ATTEMPTS("E038-too-many-register-attempts", HttpStatus.TOO_MANY_REQUESTS,
            "Too many registrations from this address, please try again in 15 minutes"),
    TOO_MANY_JOIN_ATTEMPTS("E039-too-many-join-attempts", HttpStatus.TOO_MANY_REQUESTS,
            "Too many attempts to join this grid, please try again in 15 minutes"),
    // TB-20: the order of the cells never changes during a game
    CELL_ORDER_LOCKED("E040-cell-order-locked", HttpStatus.CONFLICT,
            "The game has started: the order of the cells cannot change"),
    // TB-16: cleanup page
    ADMIN_ONLY("E041-admin-only", HttpStatus.FORBIDDEN, "Only the administrator can do this action");

    private final String code;
    private final HttpStatus status;
    private final String message;

    ErrorCode(String code, HttpStatus status, String message) {
        this.code = code;
        this.status = status;
        this.message = message;
    }

    public String getCode() {
        return code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }
}
