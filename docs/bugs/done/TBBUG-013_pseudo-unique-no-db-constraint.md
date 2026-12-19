# TBBUG-013 Pseudo uniqueness has no database constraint

**Status**: Fixed (2026-12-19)

## Found
Review of 2026-12-14 ([review-2026-12-14_agentic-specs.md](../../reviews/review-2026-12-14_agentic-specs.md),
finding P3-2). Still present on 2026-12-17.

## Problem
`ParticipationService.joinGrid` checks the pseudo with `existsByGridAndPseudoIgnoreCase`, then saves. The Liquibase
changelog has no unique index. Two players who send "Toto" for the same grid at the same moment can both pass
the check, and both rows are saved.

## Steps
1. Two anonymous players send `POST /join/{shareURL}` with pseudo "Toto" at the same moment.
2. Result: two participations "Toto" in the grid. Expected: one 409 (`E005-pseudo-used`).

## Possible fix
Add a unique index on `(grid_id, lower(pseudo))` in a new changeset and answer 409 when it is violated.
Note: H2 (used by the tests) does not support an index on an expression. A stored normalized column
(for example `pseudo_key = lower(trim(pseudo))`) with a normal unique constraint works on Postgres and H2.

## Fix
- New column `participation.pseudo_key` = `lower(trim(pseudo))`, set by `Participation` before each insert and update.
- Changeset `007-participation-pseudo-key`: adds the column, fills it for old rows, and adds the unique constraint
  `uk_participation_grid_pseudo_key` on `(grid_id, pseudo_key)`. Old duplicates keep their pseudo, but their key
  becomes `<key>#<id>` (only the oldest keeps the plain key), so the constraint can be created.
- `ParticipationService.joinGrid` checks with `existsByGridAndPseudoKey`, and answers 409 `E005-pseudo-used` when
  the insert breaks the unique constraint (the other player was saved between the check and the insert).
- Tests: `PseudoUniqueConstraintTest` (H2, real constraint), `ParticipationServiceTest`
  (`joinGrid_pseudoTakenAtTheSameMoment_isConflict`, `joinGrid_otherDatabaseError_isNotHidden`, ...),
  `LiquibaseLegacyDatabaseTest` (old duplicates are migrated).
