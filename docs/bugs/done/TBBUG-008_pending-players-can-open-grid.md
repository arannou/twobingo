# TBBUG-008 Pending players can see and open the grid

**Status**: Fixed (2026-12-16)

## Found
TB-07 implementation review.

## Problem
In APPROVAL mode, a player whose request is still PENDING sees the grid in the dashboard and can open
the player page. They cannot check cells (TBBUG-003 fix) but can read the cells and the real-time events.
`participation.md` says the player cannot see the cells until the creator approves the request.

## Steps
1. The creator sets the grid to APPROVAL mode.
2. A player joins with the link: the status is PENDING.
3. The player goes to the dashboard and clicks Play. Result: the grid is displayed. Expected: a "pending" message.

## Proposed fix
`ParticipationService.canViewGrid` should require an APPROVED participation (or the creator), and the
dashboard should show pending grids with a "pending" badge instead of a Play button.

## Fix
- `ParticipationService.canViewGrid` now needs the creator or an **approved** participation. Used by
  `GET /grids/{id}` (403 for a pending player) and by the socket `grid:join` (a pending player does not receive
  the grid events).
- `GET /grids/user` returns each grid through `ParticipationService.toDashboardMap`: new field
  `participationStatus` (`APPROVED`, `PENDING`, `KICKED`), and an empty `cells` list when the requester cannot
  view the grid.
- Frontend: `GridCard` shows a "Pending" (or "Removed") badge and no Play / Edit button. `GridPlayer` shows
  "You cannot open this grid..." when the grid cannot be loaded.
- Tests: `TwobingoControllerTest.pendingPlayer_cannotOpenTheGridUntilApproved`,
  `ParticipationServiceTest.canViewGrid_creatorAndApprovedParticipantsOnly`, `GridCard.spec.js`, `GridPlayer.spec.js`.
