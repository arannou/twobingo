# 14 dec 2026

Follow-up of [decisions-2026-12-03.md](./decisions-2026-12-03.md): all answers are applied.

## Done

| Decision (2026-12-03) | Result |
|-----------------------|--------|
| Use Liquibase | `liquibase-core` added. Changelog `src/main/resources/db/changelog/db.changelog-master.yaml`, Hibernate in `validate` mode (also in tests). `LegacyDataMigration` removed: its data backfill is now changesets `002-*`. See [database.md](../../technical/database.md). |
| Archived grid cannot be joined nor played | Join refused with 403 (TBBUG-006). Playing was already refused (409). |
| DELETE /grids/{id} creator only | 403 for other users (TBBUG-005). The delete button is shown to the creator only. |
| Bugs to ticket in docs/bugs | [docs/bugs/README.md](../../bugs/README.md). TBBUG-001 to 006 fixed (in `done/`). TBBUG-007, 008, 009 open. |
| Socket authentication with the bearer token | Sockets send `auth: { token }` (account or guest token). Refused without a valid token. `grid:join` only for users who can view the grid. |
| Notify players when a grid is deleted | New event `grid:deleted`. The player page goes to the dashboard and shows "The grid ... was deleted by its creator." |
| Commit the lockfile | `package-lock.json` removed from `frontend/.gitignore` (the file is not committed yet: nothing is committed). |
| Update NOTIFICATIONCENTER.md | Rewritten for rooms, authentication and events. The two older NOTIFICATIONCENTER_* files are marked "outdated". |
| Move TB-06/07/08 to review | Done. |
| TB-10 answers | TB-10 implemented and moved to `review/`. Spec completed with functional details and 4 acceptance criteria. [participation.md](../../technical/participation.md) updated. |

Checks:
- Backend `mvn test`: 124 tests pass (was 90).
- Frontend `npm test`: 74 tests pass (was 57). `vite build` passes.
- Manual run of the backend jar on H2 with 2 real Socket.io clients: socket refused without/with a bad token,
  anonymous join, pseudo conflict (409), guest receives `cell:changed`, a stranger socket receives nothing,
  account linking, `grid:deleted` received. All OK.
- Not checked: two real browsers end to end; Liquibase on an existing Postgres database.

## Decisions needed

1. **Account linking scope (TB-10).** The answer was "same pseudo". The implementation links only the anonymous
   games **of the same browser** (same guest token) that use this pseudo. Linking every anonymous participation
   with that pseudo in the database would let anybody take the games of another anonymous player called "TOTO"
   just by registering with the pseudo "TOTO". Consequence: games played anonymously on another device are not
   linked. Is this OK?
   Answer: ok
2. **Liquibase on the real database.** Tested on H2 only. On an existing Postgres database, the first start marks
   the old tables as created and fills empty values. It needs Postgres 13 or later (`gen_random_uuid()`).
   The old `participation.is_approved` column is kept, unused. Drop it in a later changeset?
   Answer: yes drop the column
3. **Open sockets after a change of rights.** A socket keeps its room and its identity until it reconnects: a
   player who is kicked (TB-22), or a guest whose games were just linked to an account, still receives the
   events of the grid until the next reconnection. TB-22 should remove the kicked player's socket from the room.
   Answer: yes the kicked played is unsuscribed or the room
4. **Branch size.** `agents.md` limits a branch to 1000 changes / 10 commits. The work on `agentic-specs` is not
   committed and is far above it: about 5 500 lines added in 78 files (plus 3 600 lines of `package-lock.json`),
   for TB-06, 07, 08, 09, 10, 13 and the bugs. How should it be split into branches (one per spec?) and commits?
   Answer: Update the limits to 10000 lines and 10 commits 
5. **Error messages.** Backend errors such as "This pseudo is already used in this grid" are shown as they are,
   in English only. Translate them with error codes (with TB-12 toast notifications)?
   Answer: yes, error messages must have codes in backend. This error could be "E005-pseudo-used". then the frontend translated to natural english or french
