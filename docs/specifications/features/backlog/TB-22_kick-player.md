# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

## As

A grid creator

## I want

to remove a participant from my grid

## So that

I can moderate disruptive or unwanted players

# Functionnal details

Deleting a `Participation` is described in [participation.md](../../../technical/participation.md)
("Moderation" section): access is revoked immediately via a real-time event, and re-joining follows the
grid's current join mode (see `TB-07_grid-join-settings.md`). This spec covers the creator-facing action,
exposed from the participants panel (see `TB-08_add-participants.md`).

# Acceptance criterias

- Frontend and backend compile, build and run without errors.
- Only the grid creator can kick a participant.
- The kicked participant immediately loses access to the grid (no further cell updates possible).
- If the grid is in `APPROVAL` mode, the kicked participant must be re-approved to rejoin.
