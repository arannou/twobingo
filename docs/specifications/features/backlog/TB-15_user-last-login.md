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
