# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

## As

The development team

## I want

automated unit and integration tests on both backend and frontend

## So that

I can make changes with confidence and catch regressions early

# Functionnal details

Follow the tooling, scope and conventions described in
[testing-strategy.md](../../../technical/testing-strategy.md). This spec covers writing a first baseline of
tests for the already implemented features (`TB-01` to `TB-05`), not for future ones (each future feature
spec should include its own tests as part of its own acceptance criterias).

# Acceptance criterias

- Backend: services and controllers for `Grid`, `User`, `Cell`, `Participation` have unit/integration tests
  covering the happy path and main validation errors.
- Frontend: `grid`, `user` and `notifications` stores have unit tests covering their main actions.
- All tests pass in a clean checkout (`mvn test` / frontend test command).
