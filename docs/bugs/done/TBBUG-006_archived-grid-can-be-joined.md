# TBBUG-006 An archived grid can be joined

**Status**: Fixed (2026-12-14)

## Found
TB-07 implementation review (decision log 2026-12-03 22:00, point 2). Decision: an archived grid cannot be
joined, nor played.

## Problem
`POST /join/{shareURL}` created a participation even when the grid was archived.
(Playing an archived grid was already refused: `PUT /cells/{id}` answers 409.)

## Steps
1. The creator archives a grid.
2. Another user opens the invitation link and joins.
3. Result: 200, participation created. Expected: 403.

## Fix
`ParticipationService.joinGrid` refuses archived grids with `ForbiddenException` (403).
Tests: `ParticipationServiceTest.joinGrid_archivedGrid_isForbidden`, `TwobingoControllerTest.join_archivedGrid_isForbidden`.
