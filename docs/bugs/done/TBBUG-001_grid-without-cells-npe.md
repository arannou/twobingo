# TBBUG-001 Grid without cells answers 404 instead of 400

**Status**: Fixed (2026-12-14)

## Found
Review of TB-09 / TB-13 (decision log 2026-12-03 22:48).

## Problem
`GridService.isValidGrid` read `grid.getCells()` without a null check. A grid sent without a `cells` list
threw a `NullPointerException`. In `PUT /grids/{id}` the controller catches `RuntimeException` and answered
**404 Not Found**. It should answer **400 Bad Request** with a validation message.

## Steps
1. `PUT /api/twobingo/grids/{id}` with body `{"name":"n","size":3}` (no `cells`).
2. Result: 404. Expected: 400.

## Fix
`isValidGrid` treats a missing cell list like an empty one: `ValidationException("Number of cells cannot be less than 1")`.
Tests: `GridServiceTest.createGrid_withoutCellList_isRejected`, `TwobingoControllerTest.updateGrid_withoutCells_isBadRequest`.
