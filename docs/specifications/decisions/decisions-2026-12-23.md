# 23 dec 2026

## Done

| Item | Result |
|------|--------|
| TB-24 login and token protection | Limits of login, register and join attempts, token expiry after 30 days without use, hashed tokens, failed logins logged with their address. In review. See [TB-24](../features/review/TB-24_login-and-token-protection.md) and [security.md](../../technical/security.md#authentication--credentials). |

## Decisions

1. **Limits of attempts.** The decision 2026-12-22 #3 only gives a limit for the login. `POST /users/register` and
   `POST /join/{shareURL}` still have none. Proposal: limit them in the reverse proxy, when the hosting is chosen. OK?
   Answer: handle it in the Java code. Login: 5 attempts. Register: 10 attempts. Join: 3 attempts on the same grid.

   **Applied:** `AttemptLimitService`, with 15 minutes of waiting for the three limits, see
   [security.md](../../technical/security.md#authentication--credentials).
2. **Branch size.** The limit is now 5000 changes (it was 1000), in `CLAUDE.md`.

Still waiting for an answer: 2026-12-20 #1 and #3 (production origin, `dev` profile), 2026-12-21 #1 to #3 (frontend
URLs, socket on the login page, hosting).
