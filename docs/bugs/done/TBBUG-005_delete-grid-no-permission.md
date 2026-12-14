# TBBUG-005 Any user can delete any grid

**Status**: Fixed (2026-12-14)

## Found
TB-07 implementation review (decision log 2026-12-03 22:00, point 4). Decision: only the creator can delete a grid.

## Problem
`DELETE /grids/{id}` had no permission check: any user with a valid token could delete any grid.
Players who were viewing the grid were not told.

## Steps
1. User A creates a grid. User B sends `DELETE /api/twobingo/grids/{id}`.
2. Result: 204, grid deleted. Expected: 403.

## Fix
- `GridService.deleteGrid(id, user)` is creator-only (403 for other users, 404 for an unknown grid).
- After the deletion, the backend emits `grid:deleted` `{ gridId }` to the grid room. The player page shows
  a message on the dashboard and goes back to it (decision log 2026-12-03 22:48, point 3).
- The frontend shows the delete button to the creator only.

Tests: `GridServiceTest.deleteGrid_*`, `TwobingoControllerTest.deleteGrid_isCreatorOnlyAndNotifiesTheRoom`,
`GridPlayer.spec.js` ("goes back to the dashboard with a message when this grid is deleted").
