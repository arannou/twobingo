# TBBUG-012 A change from another player can be lost during an optimistic toggle

**Status**: Open

## Found
Review of 2026-12-14 ([review-2026-12-14_agentic-specs.md](../reviews/review-2026-12-14_agentic-specs.md),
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
