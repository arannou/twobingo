# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

## As

A user

## I want

my password to be stored securely

## So that

my account stays protected even if the database is compromised

# Functionnal details

Apply the "Authentication & credentials" guidelines from
[security.md](../../../technical/security.md): passwords must be hashed (e.g. BCrypt) before being
persisted on `User.password` (see [database.md](../../../technical/database.md)), never stored in plain
text. Existing plain-text passwords, if any, must be migrated.

# Acceptance criterias

- Backend compiles, builds and runs without errors.
- New user passwords are hashed before being saved.
- Login still succeeds for correct credentials and fails for incorrect ones.
- No plain-text password is ever logged or returned by any API response.

# Implementation

- `UserService.createUser` hashes the password with the `BCryptPasswordEncoder` bean of `SecurityConfig`.
  `UserService.login` compares with `passwordEncoder.matches`.
- `UserService.updateUser` (not exposed by the API today) hashes the new password, and keeps the old hash when
  no new password is given.
- Old plain text passwords: Liquibase changeset `005-hash-plain-text-passwords` runs
  `com.twobingo.db.HashPlainTextPasswords`, see [database.md](../../../technical/database.md).
- No API response has the password: login, register and validate-token answer with a map
  (username, avatar, token). No log has the password.
- Tests: `UserServiceTest` (create, update, login), `HashPlainTextPasswordsTest` (changeset on H2).
- Not done here: reject weak passwords at registration ([security.md](../../../technical/security.md)), part of TB-19.
