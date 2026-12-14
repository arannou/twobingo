# TBBUG-007 GET /grids/{id} has no permission check for registered users

**Status**: Open

## Found
TB-07 implementation review (decision log 2026-12-03 22:00, point 4). Not fixed yet: only DELETE was decided.

## Problem
Any registered user with a valid token can read any grid with `GET /grids/{id}`, including its `shareURL`
(the invitation link). With the share link, they can then join the grid.
Anonymous players (TB-10) are already limited to the grids they joined.

## Steps
1. User A creates a grid. User B, who did not join it, sends `GET /api/twobingo/grids/{id}`.
2. Result: 200 with the grid and its `shareURL`. Expected: 403.

## Proposed fix
Use `ParticipationService.canViewGrid` (creator, or participant who is not kicked) for every requester,
like for anonymous players. Check that the grid editor and dashboard still work for the creator.
