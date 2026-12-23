# 23 dec 2026

## Done

| Item | Result |
|------|--------|
| TB-24 login and token protection | Limits of login, register and join attempts, token expiry after 30 days without use, hashed tokens, failed logins logged with their address. In review. See [TB-24](../features/review/TB-24_login-and-token-protection.md) and [security.md](../../technical/security.md#authentication--credentials). |
| TB-11 accessibility | Keyboard, labels, focus and contrast on all the pages. In review. See [TB-11](../features/review/TB-11_accessibility.md). |
| TBBUG-015 | Avatar broken on the play page and in the production build. Fixed. See [TBBUG-015](../../bugs/done/TBBUG-015_avatar-broken-outside-dashboard.md). |
| TB-20 cell order | The creator chooses a fixed order, or a random order for each player. In review. See [TB-20](../features/review/TB-20_cell-order-mode.md). |
| TBBUG-016 | Saving a grid in the editor does not undo the checks of the players any more. See [TBBUG-016](../../bugs/done/TBBUG-016_grid-edit-loses-checks.md). |
| TB-25 (part): `vue-i18n` 11 | No more known advisory in the production packages of the frontend. |

## Decisions

1. **Limits of attempts.** The decision 2026-12-22 #3 only gives a limit for the login. `POST /users/register` and
   `POST /join/{shareURL}` still have none. Proposal: limit them in the reverse proxy, when the hosting is chosen. OK?
   Answer: handle it in the Java code. Login: 5 attempts. Register: 10 attempts. Join: 3 attempts on the same grid.

   **Applied:** `AttemptLimitService`, with 15 minutes of waiting for the three limits, see
   [security.md](../../technical/security.md#authentication--credentials).
2. **Branch size.** The limit is now 5000 changes (it was 1000), in `CLAUDE.md`.

## Decisions needed

1. **Escape when editing a cell.** It keeps the typed text, like Enter. Should it undo the change instead?
   Answer: Escape resets the edition, Enter validates it.

   **Applied:** Escape restores the previous text. Leaving the field still keeps the text.
2. **Accessibility audit in the repository.** Add axe as a development dependency, to run the audit in the tests?
   Answer: yes.

   **Applied:** `axe-core` audits 13 page states in `npm test`. The colour contrast is not checked (it needs a real
   browser).
3. **TB-20: change during a game.** The creator can change the cell order at any time, also when cells are already
   checked: the cells move for the players, and the checks are kept. Is it OK, or only before the first check?
   Answer: no, when a game is started, the order of the cells is static for all the players.

   **Applied:** 409 `E040-cell-order-locked` when at least one cell is checked, also for the size of a random grid. The
   fields are disabled in the editor.
4. **TB-16: admin account.** Answer: its username and password are environment variables; the tests can use
   `admin` / `admin`.

   **Applied:** written in [TB-16](../features/backlog/TB-16_auto-cleanup-admin.md), with the questions that are still
   open. Not implemented yet.

Still waiting for an answer: 2026-12-20 #1 and #3 (production origin, `dev` profile), 2026-12-21 #1 to #3 (frontend
URLs, socket on the login page, hosting).
