# TBBUG-016 Saving a grid in the editor undoes the checks of the players

**Status**: Fixed (2026-12-23)

## Found
Code review of 2026-12-23, during TB-20.

## Problem
The editor sends all the cells with the `isChecked` value they had when it was opened, and `PUT /grids/{id}` saved it.
The checks made by the players since then were lost.

## Steps
1. The creator opens the editor of a grid.
2. A player checks a cell.
3. The creator saves. Result: the cell is not checked any more. Expected: it stays checked.

## Fix
`GridService.updateGrid` does not change `isChecked`. Only `PUT /cells/{id}` checks or un-checks a cell.

Test: `TwobingoControllerTest.updateGrid_keepsTheChecksMadeSinceTheEditorWasOpened`.
