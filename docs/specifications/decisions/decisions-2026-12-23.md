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

   **Applied:** written in [TB-16](../features/review/TB-16_auto-cleanup-admin.md). Implemented on 2026-12-25.
5. **TB-16: cleanup rules.** Answer: accounts are deleted after 2 years of inactivity, archived grids after 12 months. It
   is automatic by default, with an environment variable to change it.

   **Applied:** written in TB-16. Not implemented yet.
6. **TB-17: publisher and contact.** Answer: write "The publisher", and leave placeholders for the contact options.
   Remind it in the next reviews.

   **Applied:** written in TB-17, and in the reminders of `CLAUDE.md`. Not implemented yet.
7. **`dev` profile** (2026-12-20 #3). Answer: yes.
8. **Frontend URLs** (2026-12-20 #2, 2026-12-21 #1). Answer: the site and the API share the same address.
9. **Socket on the login page** (2026-12-21 #2). Answer: open the socket only after a login or a join.

   **Applied (7 to 9):** in a separate pull request, branch `claude/daily-2026-12-23-tb25`.

10. **TB-16: grids of a deleted account.** Answer: they are deleted with the account. A player who is playing one of them
    gets a notification and goes back to the home page.
11. **TB-16: rules of the admin account.** Answer: yes, the application does not start with a weak admin password, or
    when a normal user already has the admin username.

    **Applied (10 and 11):** written in TB-16, which is ready to be implemented.
12. **Hosting** (2026-12-21 #3). Answer: study a free frontend (GitHub Pages or Firebase) and a backend billed by use.

    **Applied:** option D of the [hosting study](../../technical/hosting-study.md), in the pull request of TB-25. The
    choice of the host is still open.

13. **Host.** Answer: Firebase + Cloud Run + Neon. Up to 30 seconds of loading is accepted, with a loading screen.

    **Applied:** [TB-26](../features/in-progress/TB-26_hosting-firebase-cloud-run.md). The first deployment is to do with
    the accounts of the owner, see the [guide](../../technical/hosting-cloud-run.md).

14. **Production address** (2026-12-20 #1). Answer: start with the free address `https://twobingo.web.app`.

    **Applied:** in `service.yaml`, `firebase.json` and the guide. The name must still be reserved in Firebase.
