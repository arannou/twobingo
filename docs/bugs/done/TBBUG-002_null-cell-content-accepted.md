# TBBUG-002 Cells with null content pass the "not empty" check

**Status**: Fixed (2026-12-14)

## Found
Review of TB-09 / TB-13 (decision log 2026-12-03 22:48).

## Problem
`GridService.isValidGrid` checks that the grid has some text by joining all cell contents. A `null`
content was joined as the text `"null"`, so a grid with only empty cells was accepted.

## Steps
1. `POST /api/twobingo/grids` with cells `[{"position":0},{"position":1}]` (no content).
2. Result: 201, grid created. Expected: 400.

## Fix
The check now looks for at least one cell with a non-blank content; `null` and blank contents do not count.
Tests: `GridServiceTest.createGrid_withOnlyNullOrBlankContents_isRejected`,
`TwobingoControllerTest.createGrid_withOnlyNullContents_isBadRequest`.
