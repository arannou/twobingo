# 22 dec 2026

## Done

| Item | Result |
|------|--------|
| TBBUG-014 (high priority) | `PUT /grids/{id}` could change and take the cells of any other grid. Fixed. See [TBBUG-014](../../bugs/done/TBBUG-014_update-grid-takes-cells-of-other-grids.md). |
| TB-19 OWASP review | The 10 categories are reviewed, see [security.md](../../technical/security.md#owasp-top-10-review-2026-12-22-tb-19). Fixed: input limits, password rules, socket message size (64 KB), Spring Boot 3.5.16, `ws`. TB-19 moved to `features/done/`. |
| New backlog items | [TB-24](../features/review/TB-24_login-and-token-protection.md) and [TB-25](../features/backlog/TB-25_production-settings-and-dependencies.md) track the other findings. |

## Decisions needed

1. **Password rules.** `security.md` asks for a minimum length and no common passwords, without a number. The rule is
   now: 8 characters or more, not in a short list of common passwords, not the username. Only new accounts are
   concerned. OK?
   Answer: 8 characters is OK.

   **Applied:** no change needed.
2. **Who can edit a grid?** `PUT /grids/{id}` accepts every approved participant, not only the creator. In `OPEN` mode,
   any registered player with the link can change the name, the size and all the cells. Keep it, or creator only?
   Answer: the creator edits the grid.

   **Applied:** `PUT /grids/{id}` is creator-only (403 `E014-creator-only`), and the edit button is only shown to the
   creator. The other players can still check cells.
3. **TB-24.** Which limits (proposal: 10 failed logins, then 15 minutes of waiting) and which token lifetime
   (proposal: 30 days)? Should it be done before the public deployment?
   Answer: OK for 10 failed logins then 15 minutes (per username and IP address), 30 days without use (guest tokens do
   not expire), and before the public deployment.

   **Applied:** written in TB-24, which is ready to be implemented. Not implemented yet.

Still waiting for an answer: 2026-12-20 #1 and #3 (production origin, `dev` profile), 2026-12-21 #1 to #3 (frontend
URLs, socket on the login page, hosting).
