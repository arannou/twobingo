# 03 dec 2026 - 22:00

Risks:
1. Data conversion. The project has no migration tool, and Hibernate's auto-update adds the new columns empty. A new startup step, LegacyDataMigration, fills them from the old data and only touches empty values. It was tested on the in-memory database only, not on a real existing Postgres database. The old is_approved column stays in the database, unused. Adopting Flyway or Liquibase would be cleaner; that's your call.
Answer: choose liquibase.
2. Choices the agent made where the specs are silent:
   - Rejecting a request deletes it, so the player can ask again.    Answer: Good
   - A kicked player who tries to rejoin is refused.                 Answer: Good
   - People can still join an archived grid.                         Answer: No, an archived grid cannot be joined, neither played.
   - The join page needs a logged-in user, and after logging in they have to reopen the link. Answer: Good
3. Behavior change: saving a grid through PUT /grids/{id} no longer changes its archived flag or its creator. Before, any approved participant could archive a grid that way, and the creator was overwritten with null. Answer: Good
4. Existing problems, left as they were:
   - GET /grids/{id} and DELETE /grids/{id} have no permission check, and GET now also returns the share link ID.
      Answer: DELETE can be done only by creator.
   - Pending players still see and can open the grid. Answer: we'll fix this later
   - The dashboard's "Only created by me" checkbox calls a function that doesn't exist, so it errors when clicked. Answer: this is a feature for later



│                │ ⚠️ The panel lists approved players with their pseudo and color. The creator also sees pending requests     │
│ TB-08          │ with approve and reject buttons. Live updates are not built: the existing Socket.io code has no per-grid    │
│ Participants   │ rooms, so that is TB-09 work. The list refreshes after the creator's own actions, and there is a Refresh    │
│                │ button.

# 03 dec 2026 - 22:40

## TB-10 handle unregistered users — BLOCKED (functional answers needed)

TB-10 is still in BACKLOG: no functional details, and the only acceptance criterion is "compiles".
It also conflicts with `docs/technical/participation.md`, which states that linking past anonymous
participations to a newly created account is out of scope. Moved to `features/blocked/` until answered:

1. Is linking anonymous participations to an account now in scope (overriding participation.md)?
Answer: yes, update participation.md with feature ID
2. How is ownership of an anonymous participation proved (browser token/localStorage, same pseudo on the same grid, a claim code)?
Answer: same pseudo
3. Does the anonymous join flow itself (join with only a pseudo, `Participation.user = null`) belong to TB-10 or to an existing spec?
Answer: Yes it's TB-10
4. What happens on conflicts (account already participates in the same grid, pseudo already used)?
Answer: pseudo already used : that's why pseudo and usernames are distinct. A registred user with username "TOTO" can join a grid with pseudo "TITI" then another with psuedo "TATA". When joining a grid, the sugessted pseudo is the username, but user can change it. If pseudo it already used in the grid, an error is raised and the joiner must pick another.
If account already participates in the same grid, hum this should not happen. Once the user has joined the grid, they is in the list of participants (until kicked). If user goes back to main page or quits the app and goes back, the access to the grid is still available for them.
5. Acceptance criteria to validate the feature.

## TB-09 — event contract chosen for the backend/frontend split

- Client emits `grid:join` / `grid:leave` with `{ gridId }`; backend adds/removes the socket in room `grid:{gridId}`.
- Backend emits to that room only: `cell:changed` `{ gridId, cellId, isChecked }` and `grid:updated` `{ gridId }` (minimal payload, no shareURL leak; clients refetch via REST).
- On reconnect, the client re-joins the room and refetches the grid (REST) to resync.
- TB-08 participants list reuses this room for refreshes (closes the TB-08 live-update gap).

# 03 dec 2026 - 22:48

## TB-09 / TB-13 — moved to REVIEW, open decisions

Checks: `mvn -B clean package` (90 tests) and frontend `npm test` (57 tests) + `vite build` all pass.
Not verified end-to-end with two browsers against a running backend.

Decisions needed:
1. Socket authorization: `grid:join` is not restricted (sockets carry no user identity; `register` is
   commented out). Authenticate sockets with the bearer token at handshake? (fits TB-19 security hardening)
Answer: OK
2. Bugs found, not fixed (behavior changes) — fix now or ticket them?
   - `GridService.isValidGrid`: `cells == null` → NPE → 404 instead of 400.
   - Cells with `null` content pass the "not empty" check (concatenated as "null").
   - `PUT /cells/{cellId}`: no participant check; unknown cell → 500.
   - Security filter answers 403 instead of 401 for missing/invalid tokens.
Answer: ticket them in docs/bugs, with id TBBUG-XXX. where XXX is incremented. When a bug is fixed, it is move to docs/bugs/done.
3. `DELETE /grids/{id}` emits no realtime event — should participants be notified?
If a participant is viewing of playing the grid, they get a message about the deletion and are redirected to home.
4. `frontend/package-lock.json` is gitignored → test tooling versions not pinned. Commit the lockfile?
OK
5. NOTIFICATIONCENTER.md still documents the old global broadcast — update it as part of TB-09 review?
Update doc
6. TB-06/07/08 (implemented earlier) are still in `features/backlog/` — move them to `review/`?
yes
