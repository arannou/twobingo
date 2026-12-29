# TBBUG-024 A late grid answer undoes checks, or shows the wrong grid

**Status**: Fixed (2026-12-27)

## Found
Code review of the real-time sync.

## Problem
`refreshGrid` and `fetchGridById` (`frontend/src/stores/grid.js`) replaced the selected grid with the REST answer,
without looking at what happened during the request: `cell:changed` events, checks of the player, a newer reload, or
another grid opened. During the first load, `cell:changed`, `grid:updated` and the reload on connection were dropped.

## Steps
1. Player A plays a grid. Player C joins it: A receives `grid:updated` and reloads the grid.
2. During this request, player B checks a cell and A receives `cell:changed`.
3. The answer, older than the check, arrives. Result: the cell is un-checked for A until the next reload.

## Fix
- Store: the changes received during a load are kept and put on its answer. A toggle in flight keeps its optimistic
  value; if it fails, the cell goes back to the value of the loaded grid.
- Store: an answer older than the applied one is ignored. `fetchGridById` selects its grid only if it is the latest
  call and no other grid was opened; the previous grid is unselected when the load starts.
- `GridPlayer.vue`: a reload asked during the first load is done after it. The late failure of a previous grid is
  ignored.

Limit: a change missed because the socket was closed is still fixed only by the reload on reconnection.

Tests: `grid.spec.js` and `GridPlayer.spec.js`, "TBBUG-024" sections.
