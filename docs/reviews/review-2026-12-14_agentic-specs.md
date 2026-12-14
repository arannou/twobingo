# Review 2026-12-14: branch `agentic-specs` compared to `main`

- **Scope**: 4 commits ahead of `main`, plus uncommitted and untracked changes (about 70 files).
  Not checked: `frontend/package-lock.json`, `target/`, the deleted `agents/` folder.
- **Specs**: TB-06, TB-07, TB-08, TB-09, TB-10, TB-13 (in `docs/specifications/features/review/`), and the bug
  fixes TBBUG-001 to 006 (`docs/bugs/done/`). The open bugs TBBUG-007, 008 and 009 are known and not reported again.
- **References**: `decisions-2026-12-03.md`, `decisions-2026-12-14.md`, `participation.md`, `database.md`,
  `NOTIFICATIONCENTER.md`, `agents.md`.
- **Reviewer**: code-reviewer agent (read-only). P1-1 and P2-1 were checked again in the code.

## Verdict

**Approve with changes.** Fix P1-1 before merging, and P2-1 if possible. The P3 items can go to the backlog.
No review can prove the code has no bugs.

## Findings

### P1-1: an unknown guest token blocks the anonymous player for good (TB-10)

- **Where**:
  - `service/AccessService.java` `resolveToken`: a guest token is valid only while a participation row still has it.
  - `controller/TwobingoController.java` `joinGrid`: any non-blank token goes through `resolveHeader`, so an unknown token gets 401.
  - The rows that hold the token disappear in three ways: `ParticipationService.reject` deletes the row; `GridService.deleteGrid` deletes rows through the cascade; `ParticipationService.linkGuestParticipations` sets `guestToken = null`.
  - Frontend `services/guestSession.js` / `services/api.js`: `guestSession.clear()` is never called.
- **Failure scenario**:
  1. An anonymous player joins an APPROVAL grid. The creator rejects the request, and the row is deleted.
  2. The browser still has the guest token. On every request it sends a token the server does not know.
  3. `POST /join/...` answers 401 "Invalid token". The dashboard shows an error. The socket is refused.
  4. The player can never join anonymously from this browser again, unless they clear localStorage by hand.
- **Same problem in two other cases**:
  - The creator deletes the guest's only grid.
  - A guest registers, all their games are linked, then they log out: `getAuthToken()` falls back to the old guest token.
- **Fix**:
  - Backend: in `joinGrid`, treat an unknown token like "no token", so a new guest token is created.
  - Frontend: clear `guestSession` when the guest token gets a 401, and after a register that linked every guest game.
  - Test: join, then the creator rejects, then join again with the old token.

### P2-1: an archived grid can still be changed with `PUT /grids/{id}` (TB-06, decision of 2026-12-03)

- **Where**:
  - `service/GridService.java` `updateGrid`: no archived check, and the cells' `isChecked` values come from the client.
  - `controller/TwobingoController.java` `updateGrid`: only checks that the user is an approved participant.
  - `frontend/.../GridCard.vue`: the edit button shows for archived grids too.
- **Failure scenario**: an approved participant opens the "Archived" list, clicks edit and saves. The name, the cells and their checked states change, and all viewers receive `grid:updated`. Changing a cell with `PUT /cells` is refused (409) on the same grid.
- **Fix**:
  - In `updateGrid`, refuse archived grids with 409, the same as `checkCell`.
  - Hide or disable the edit button for archived grids.
  - Add a controller test.

### P3-1: a change from another player can be lost during an optimistic toggle (TB-09)

- **Where**: `frontend/src/stores/grid.js`. `applyCellChange` ignores `cell:changed` while a local toggle of the same cell is still in flight, and `toggleCell` does not use the server answer.
- **Failure scenario**:
  1. A checks cell 5, and the request is in flight.
  2. B unchecks cell 5. The server handles A's request, then B's, so cell 5 ends unchecked.
  3. B's event reaches A before A's HTTP answer, and A ignores it.
  4. A shows "checked" until the next `grid:updated` or reconnection.
- **Fix**: keep the last ignored event of each pending cell and apply it when the request ends. Or call `refreshGrid` if an event was ignored.

### P3-2: pseudo uniqueness has no database constraint (TB-10)

- **Where**: `ParticipationService.joinGrid` checks with `existsByGridAndPseudoIgnoreCase`, then saves. The changelog has no unique index.
- **Failure scenario**: two players send "Toto" for the same grid at the same moment. Both checks pass, and both rows are saved.
- **Fix**: add a unique index on `(grid_id, lower(pseudo))` in a new changeset, and answer 409 when it is violated.

### P3-3: creating the account and linking the guest games are not one transaction (TB-10)

- **Where**: `TwobingoController.createUser` calls `userService.createUser`, then `linkGuestParticipations`, without `@Transactional`.
- **Failure scenario**: a database error during linking answers 400, but the account already exists. When the user tries again, they get "username already exists".
- **Fix**: do both steps in one `@Transactional` service method.

## Spec and bug compliance

| Item | Status | Reason |
|------|--------|--------|
| TB-06 archive grid | Partial | Archiving is creator-only and the dashboard filter works, but an archived grid can still be edited (P2-1). |
| TB-07 join settings | Met | Join mode and share link, creator-only setting, switching to OPEN approves the pending players. |
| TB-08 participants | Met | Approved players with pseudo and color. The creator can approve or reject. Live refresh. |
| TB-09 real-time sync | Met, with risk | Per-grid rooms, socket auth, access check on `grid:join`, the 3 events, resync on reconnection. Risks: P3-1, and only 5 reconnection attempts. |
| TB-10 unregistered users | Partial | Anonymous join, pseudo conflict, guest dashboard and linking work. P1-1 breaks it after a reject, a grid delete or a full link. |
| TB-13 tests | Mostly met | 124 backend + 74 frontend tests. Gaps: no frontend tests for Login (linking), GridParticipants, GridCard, Dashboard or the GridEditor join mode; no test for P1-1 or P2-1. The 80% coverage target is not measured. |
| TBBUG-001 | Met | A grid without cells answers 400. |
| TBBUG-002 | Met | Null or blank contents do not count. |
| TBBUG-003 | Met | Only approved participants can check cells; an unknown cell answers 404. |
| TBBUG-004 | Met | A missing or invalid token answers 401. |
| TBBUG-005 | Met | Delete is creator-only and sends `grid:deleted`. |
| TBBUG-006 | Met | An archived grid cannot be joined (403). |

## Checks

- `mvn -B -q test`: 124 tests, 0 failures, 0 errors.
- `cd frontend && npm test`: 7 files, 74 tests, all pass.
- Earlier the same day: `vite build` passed, and a manual run of the backend on H2 with 2 real Socket.io clients passed (see `decisions-2026-12-14.md`).

## Risks

- **Security**:
  - Access control on the new endpoints is right. Guest tokens get 401 on endpoints that need an account. Moderation is creator-only. The guest token is only in the join answer. Linking is limited to the browser's own guest token.
  - Development logging (`BasicBinder=TRACE`, `spring.mvc.log-request-details=true` in `application.properties`) can write tokens, now also guest tokens, to the logs. Turn it off outside development (see TB-19).
- **Data migration**:
  - The Liquibase changelog works on a new database: the tests build the H2 database from it.
  - It should work on an existing Hibernate database: the `001-*` changesets are only marked as run, the `002-*` changesets add columns only when missing, and the backfills only change NULL values.
  - It needs Postgres 13 or later, and it was never run on a real Postgres database. Run it once on a copy of the real database before deploying.
- **Real-time**:
  - P3-1.
  - After 5 failed reconnection attempts the socket stops trying, until the next login or logout.
  - A socket keeps the identity it had when it connected (already in `decisions-2026-12-14.md`).
- **Process**: the branch is far above the `agents.md` limit (1000 changes / 10 commits), and nothing is committed. Already asked in `decisions-2026-12-14.md`.

## Actions before merge

1. Fix P1-1 (backend and frontend) and add its test.
2. Fix P2-1 and add its test.
3. Decide on the open questions in `decisions-2026-12-14.md` (linking scope, branch split).
4. Ticket P3-1, P3-2 and P3-3 (as TBBUG-010 to 012, or in the backlog).

Tickets concerned by this review have been moved to /done.