# TBBUG-012 A change from another player can be lost during an optimistic toggle

**Status**: Fixed (2026-12-19)

## Found
Review of 2026-12-14 ([review-2026-12-14_agentic-specs.md](../../reviews/review-2026-12-14_agentic-specs.md),
finding P3-1). Still present on 2026-12-17.

## Problem
In `frontend/src/stores/grid.js`, `applyCellChange` ignores `cell:changed` while a local toggle of the same cell
is in flight (`pendingCellToggles`), and `toggleCell` does not use the server answer. The last change of another
player can be lost: the cell shows a wrong state until the next `grid:updated` or reconnection.

## Steps
1. Player A checks cell 5. The request is in flight.
2. Player B unchecks cell 5. The server handles A's request, then B's: cell 5 ends unchecked.
3. B's event reaches A before A's HTTP answer, and A ignores it.
4. Result: A shows "checked". Expected: A shows "unchecked".

## Possible fix
Keep the last ignored event of each pending cell and apply it when the request ends, or call `refreshGrid`
when an event was ignored.

## Fix
`frontend/src/stores/grid.js`: for each cell with a toggle in flight, the store counts the successful requests and
keeps the `cell:changed` events it received (count and last event). The server sends one event per successful
request, in the order it handles them. When the last request ends:
- if the number of kept events is at least the number of successful requests, all our echoes are in, so the last
  kept event is the server state and is applied;
- else our missing echoes come later and are applied normally, in the server order.

A failed request sends no echo, so a change of another player during a failed toggle is also applied.
Limit: if the socket drops before the missing echoes arrive, the reconnection refetch (`refreshGrid`) fixes the state.

Tests: `frontend/src/stores/__tests__/grid.spec.js`, `applyCellChange (cell:changed)` (TBBUG-012 cases).
