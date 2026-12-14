# TBBUG-007 GET /grids/{id} has no permission check for registered users

**Status**: Fixed (2026-12-14)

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

## Fix
`TwobingoController.getGridById` now calls `ParticipationService.canViewGrid` for every requester, not only for
anonymous players: the creator and the participants who are not kicked get 200, other users get 403.
`canViewGrid` is not changed: pending players can still open the grid (this is TBBUG-008).
The frontend still works: the join page only calls `POST /join/{shareURL}`, and the grid player and grid editor
call `GET /grids/{id}` after the join, as creator or participant.
Tests: `TwobingoControllerTest.getGrid_isOnlyForCreatorAndParticipants` (stranger 403, creator 200,
participant 200), `TwobingoControllerTest.anonymousPlayer_cannotOpenAGridTheyDidNotJoin`.
