# TBBUG-014 Updating a grid can change the cells of another grid

**Status**: Fixed (2026-12-22)

## Found
OWASP review of 2026-12-22 (TB-19, Broken Access Control).

## Problem
`PUT /grids/{id}` checks that the user is an approved participant of the grid `{id}`, but `GridService.updateGrid`
loaded the cells with the ids of the body, without checking their grid. Any registered user could send the cell
ids of another grid (the ids are sequential numbers): the cells got a new content and **moved** to the user's grid.
The other grid lost its cells.

## Steps
1. User A creates a grid. User B creates another grid.
2. User B sends `PUT /grids/{grid of B}` with a cell `{ "id": <cell of A>, "content": "hacked" }`.
3. Result: 200, the cell of A is now in the grid of B. Expected: an error, and nothing changes.

## Fix
- `GridService.updateGrid` only loads the cells of the updated grid. Any other cell id answers 404
  `E011-cell-not-found`. The check is done before the first save.
- New cells (without id) cannot make the grid bigger than size x size (400 `E024-too-many-cells`). Before, each
  update could add more cells.
- Tests: `TwobingoControllerTest.updateGrid_withCellOfAnotherGrid_isNotFoundAndCellUnchanged` (fails with the old
  code), `GridServiceTest` (`updateGrid_withCellOfAnotherGrid_isRejectedBeforeAnySave`,
  `updateGrid_updatesOwnCellAndAddsNewOne`, `updateGrid_newCellsOverTheGridSize_isRejected`).
