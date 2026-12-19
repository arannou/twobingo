# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

**Status**: Done (2026-12-19)

## As

A player

## I want

to be notified when I complete a full grid with all checked cells

## So that

I know the game is over

# Functionnal details
 This is not a traditionnal bingo where we win by checking a line or column or diagonal.
 In twobingo, all users play with the same grid, and they collectivelly win by checking all cells, together. If a cell is checked by a player, it is checked for all players.
 So depending on a grid size, compute the amount of checked cells to win: 9 for a 3*3 grid...
  Broadcast the win in real time
to all participants using the existing infrastructure described in
[NOTIFICATIONCENTER.md](../../../../NOTIFICATIONCENTER.md).

# Acceptance criterias

- Frontend and backend compile, build and run without errors.
- Checking the last cell of the grid (all the cells checked) triggers a win notification. The players win
  together: there is no single winner, and no win on a row, column or diagonal (see functional details).
- All connected participants are informed in real time that the grid is complete.
- Win detection works correctly for every supported grid size (3x3, 4x4, 5x5).

Note: the first criterion was "completing a row, column or diagonal triggers a win notification for the winning
participant". It was changed to follow the functional details above (collective win on all the cells).

# Implementation

- Rule: the grid is complete when it has `size x size` checked cells (9 for 3x3, 16 for 4x4, 25 for 5x5).
  A grid with empty cells cannot be played at all: checking a cell answers 409 `E033-grid-not-full`, and the grid
  page shows a message with read-only cells (decision 2026-12-19 #2, see
  [decisions-2026-12-19.md](../decisions/decisions-2026-12-19.md)).
- Backend: `GridService.checkCell` counts the checked cells (`CellRepository.countByGrid_IdAndIsCheckedTrue`)
  when a cell goes from unchecked to checked. If the grid is now complete, `GridSyncService.notifyGridCompleted`
  sends `grid:completed` with `{ gridId }` to the room `grid:{gridId}`, after `cell:changed`.
  Checking an already checked cell, or un-checking a cell, never sends the event.
- Frontend: `isGridComplete(grid)` in `stores/grid.js` (same rule) and the store getter `selectedGridComplete`.
  `GridPlayer.vue` shows a "Grid complete!" banner in a `role="status"` / `aria-live="polite"` area while all the
  cells are checked; it is also shown after a reload. On `grid:completed` the grid is refetched (REST), so a
  player who missed a `cell:changed` event still sees the win. If a cell is un-checked, the banner goes away.

# Tests

- Backend: `GridServiceTest` (event on the last cell only, not on a second check or an un-check, rule per size,
  grid with empty cells refused),
  `GridSyncServiceTest` (`grid:completed` payload), `TwobingoControllerTest` (2x2 grid on H2: the event is sent once,
  on the 4th check; a 3x3 grid with 2 cells answers `E033-grid-not-full`).
- Frontend: `grid.spec.js` (`isGridComplete` for 3x3, 4x4, 5x5, missing cells; `selectedGridComplete` follows
  `cell:changed`; `isGridFull`), `GridPlayer.spec.js` (`grid:completed` listener, win banner, read-only grid with
  empty cells).
