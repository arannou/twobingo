# 19 dec 2026

## Done

| Item | Result |
|------|--------|
| TB-21 completion detection | Implemented and moved to `features/done/`. When a check makes the grid complete (`size x size` checked cells), the room gets `grid:completed` with `{ gridId }`, and the grid page shows a "Grid complete!" banner. See [TB-21](../features/done/TB-21_completion-detection.md) and [NOTIFICATIONCENTER.md](../../../NOTIFICATIONCENTER.md). |

Checks:
- Backend `mvn test`: 191 tests pass. Run with `-Djava.version=21 -Dmaven.compiler.release=21`, because only JDK 21
  is installed in the cloud session (the project needs JDK 25).
- Frontend `npm test`: 132 tests pass. `vite build` passes. No lint is configured.

## Decisions needed

1. **TB-21: acceptance criteria.** The first criterion was "completing a row, column or diagonal triggers a
   win notification for the winning participant". It contradicts the functional details (all players win together
   when all the cells are checked). The functional details were followed, and the criterion was rewritten. OK?
   Answer: it's ok, the winning criteria is the full grid, together.

   **Applied:** no change needed.
2. **TB-21: grid with empty positions.** A grid can be saved with less than `size x size` cells (for example 7 cells
   in a 3x3 grid). The spec says "9 for a 3*3 grid", so such a grid can never be complete. Options:
   a. keep it: the creator must fill every cell to make a winnable grid;
   b. count only the existing cells (7 checked cells win a 3x3 grid with 7 cells);
   c. refuse to save a grid with empty positions (new validation error).
   Answer: a grid cannot be played if there are remaining empty cells.

   **Applied:** the grid can still be saved with empty cells (the creator fills them later), but it cannot be
   played: `PUT /cells/{cellId}` answers 409 `E033-grid-not-full` while the grid has less than `size x size` cells
   with a content (`GridService.isGridFull`). The grid page shows "This grid has empty cells..." and the cells are
   read-only (`isGridFull` in `stores/grid.js`). See [error-codes.md](../../technical/error-codes.md).
3. **TB-23 acceptance criteria.** TB-23 ("Fix found bugs") has the acceptance criteria of TB-11 (accessibility
   audit, keyboard navigation). All the bugs of the last review (2026-12-14) and of `docs/bugs` are fixed. Is TB-23
   done, or should the accessibility work (TB-11) be done under TB-23?
   Answer: TB-23 can be considered done, another recipe will cover future work.

   **Applied:** TB-23 moved to `features/done/` with a "Result" section. The accessibility work stays in TB-11.
