# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

## As

A user / administrator

## I want

the application to record when a user last logged in

## So that

inactive accounts can later be identified for cleanup (see `TB-16_auto-cleanup-admin.md`)

# Functionnal details

Add a `lastLoginAt` field to the `User` entity (extending the model described in
[database.md](../../../technical/database.md)), updated on every successful login.

# Acceptance criterias

- Backend compiles, builds and runs without errors.
- `lastLoginAt` is set on first login and updated on every subsequent successful login.
- The field is never updated on failed login attempts.

# Implementation

- `User.lastLoginAt`, column `useraccount.last_login_at` (Liquibase changeset `006-useraccount-last-login-at`).
- `UserService.login` sets it to now, only when the password is correct. Registration does not set it: the
  value stays `null` until the first login.
- The value is not sent by the API.
- Tests: `UserServiceTest` (`login_returnsTokenForValidCredentials`, `login_updatesLastLoginAtOnEverySuccessfulLogin`,
  `login_withWrongPassword_returnsEmpty`), `HashPlainTextPasswordsTest` (the column exists after Liquibase).
