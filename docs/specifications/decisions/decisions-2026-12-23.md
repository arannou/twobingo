# 23 dec 2026

## Done

| Item | Result |
|------|--------|
| TB-24 login and token protection | Login limit, token expiry after 30 days without use, hashed tokens, failed logins logged with their address. In review. See [TB-24](../features/review/TB-24_login-and-token-protection.md) and [security.md](../../technical/security.md#authentication--credentials). |

## Decisions needed

1. **Register and join limits.** The decision 2026-12-22 #3 only gives a limit for the login. `POST /users/register` and
   `POST /join/{shareURL}` still have none. Proposal: limit them in the reverse proxy, when the hosting is chosen. OK?

Still waiting for an answer: 2026-12-20 #1 and #3 (production origin, `dev` profile), 2026-12-21 #1 to #3 (frontend
URLs, socket on the login page, hosting).
