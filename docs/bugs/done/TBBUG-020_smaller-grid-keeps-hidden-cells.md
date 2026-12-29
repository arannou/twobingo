# TBBUG-020 A grid cannot be made smaller

**Status**: Fixed (2026-12-25)

## Found
Daily code review.

## Problem
The editor sent the cells hidden by a smaller size. A full 4x4 grid changed to 3x3 was refused (`too many cells`), also
when creating it. A grid with empty cells was saved, but its hidden cells were counted to know if it is full or complete.

## Steps
1. Open the editor of a full 4x4 grid, choose the size 3x3 and save.
2. Result: an error. The grid should be saved with its first 9 cells.

## Fix
- `GridEditor.vue` only sends the visible cells. The texts come back if the bigger size is chosen again before saving.
- `GridService.updateGrid` deletes the cells after the last position, in the same transaction as the other changes.

A grid that already has hidden cells is repaired the next time its creator saves it.

Tests: `GridEditor.spec.js`, `GridResizeApiTest`.
