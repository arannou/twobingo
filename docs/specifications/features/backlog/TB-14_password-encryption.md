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
