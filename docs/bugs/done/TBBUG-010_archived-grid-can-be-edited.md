# TBBUG-010 An archived grid can be edited

**Status**: Fixed (2026-12-14)

## Found
Review of 2026-12-14 ([review-2026-12-14_agentic-specs.md](../../reviews/review-2026-12-14_agentic-specs.md),
finding P2-1). Decision of 2026-12-03 (TB-06): an archived grid is read-only.

## Problem
`PUT /grids/{id}` did not check if the grid was archived. An approved participant could open the "Archived" list,
click edit and save: the name, the cells and their checked states changed, and all viewers received `grid:updated`.
Checking a cell with `PUT /cells/{id}` on the same grid was already refused (409).

## Steps
1. The creator archives a grid.
2. The creator (or an approved participant) sends `PUT /api/twobingo/grids/{id}` with a new name.
3. Result: 200, grid changed. Expected: 409, grid unchanged.

## Fix
- `GridService.updateGrid` throws `IllegalStateException` when the grid is archived, before any change, like
  `checkCell`. `TwobingoController.updateGrid` catches it before `RuntimeException` and answers 409.
- Frontend: `GridCard.vue` hides the edit button when the grid is archived.

Tests: `GridServiceTest.updateGrid_onArchivedGrid_isRejectedAndGridUnchanged`,
`TwobingoControllerTest.updateGrid_onArchivedGrid_isConflictAndGridIsUnchanged`,
`frontend/src/components/GridComponents/__tests__/GridCard.spec.js`.
