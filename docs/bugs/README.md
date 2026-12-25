# Bugs

Each bug has its own file `TBBUG-XXX_<short-description>.md`, where `XXX` is the next free number.
Open bugs are in this folder. When a bug is fixed, its file is moved to [done/](./done/).

A bug file contains:
- **Found**: when and how the bug was found
- **Problem**: what happens, and what should happen
- **Steps**: how to reproduce it
- **Fix**: (when fixed) what was changed and which test covers it

## Open

None.

## Fixed

| Id | Title |
|----|-------|
| [TBBUG-001](./done/TBBUG-001_grid-without-cells-npe.md) | Grid without cells answers 404 instead of 400 |
| [TBBUG-002](./done/TBBUG-002_null-cell-content-accepted.md) | Cells with null content pass the "not empty" check |
| [TBBUG-003](./done/TBBUG-003_check-cell-no-permission.md) | PUT /cells/{cellId}: no participant check, unknown cell is 500 |
| [TBBUG-004](./done/TBBUG-004_missing-token-is-403.md) | Missing or invalid token answers 403 instead of 401 |
| [TBBUG-005](./done/TBBUG-005_delete-grid-no-permission.md) | Any user can delete any grid |
| [TBBUG-006](./done/TBBUG-006_archived-grid-can-be-joined.md) | An archived grid can be joined |
| [TBBUG-007](./done/TBBUG-007_get-grid-no-permission-check.md) | GET /grids/{id} has no permission check for registered users |
| [TBBUG-008](./done/TBBUG-008_pending-players-can-open-grid.md) | Pending players can see and open the grid |
| [TBBUG-009](./done/TBBUG-009_grid-users-endpoint-exposes-users.md) | GET /grids/{gridId}/users returns full user entities |
| [TBBUG-010](./done/TBBUG-010_archived-grid-can-be-edited.md) | An archived grid can be edited |
| [TBBUG-011](./done/TBBUG-011_register-and-link-not-one-transaction.md) | Creating the account and linking the guest games are not one transaction |
| [TBBUG-012](./done/TBBUG-012_cell-change-lost-during-toggle.md) | A change from another player can be lost during an optimistic toggle |
| [TBBUG-013](./done/TBBUG-013_pseudo-unique-no-db-constraint.md) | Pseudo uniqueness has no database constraint |
| [TBBUG-014](./done/TBBUG-014_update-grid-takes-cells-of-other-grids.md) | Updating a grid can change the cells of another grid |
| [TBBUG-015](./done/TBBUG-015_avatar-broken-outside-dashboard.md) | The avatar is broken on the play page and in the production build |
| [TBBUG-016](./done/TBBUG-016_grid-edit-loses-checks.md) | Saving a grid in the editor undoes the checks of the players |
| [TBBUG-017](./done/TBBUG-017_owner-filter-does-nothing.md) | The "owner only" filter of the dashboard does nothing |
| [TBBUG-018](./done/TBBUG-018_weak-password-check-on-base64.md) | Weak passwords are accepted at registration |
| [TBBUG-019](./done/TBBUG-019_create-opens-last-played-grid.md) | "Create" can overwrite the last played grid |
| [TBBUG-020](./done/TBBUG-020_smaller-grid-keeps-hidden-cells.md) | A grid cannot be made smaller |
| [TBBUG-021](./done/TBBUG-021_password-outside-latin1-blocks-form.md) | A password with "€" or "œ" blocks the login page |
