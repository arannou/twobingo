# Security Guidelines

This document centralizes security requirements applicable to the whole application, as defined in
[requirements.md](../product/requirements.md) ("OWASP recommendations respected"). Feature specs that touch
security (`TB-14_password-encryption.md`, `TB-19_app-security-hardening.md`, `TB-16_auto-cleanup-admin.md`)
reference this file instead of repeating these rules.
See also `agents/instructions/security-and-owasp.instructions.md` for coding-time guidance used by the
agentic coding assistant.

## Authentication & credentials

- Passwords must never be stored in plain text. Use a strong, salted hashing algorithm (e.g. BCrypt).
- Reject weak passwords at registration (minimum length, no common passwords). `UserService.checkNewPassword`:
  8 characters or more, 72 bytes or less (BCrypt limit), not a very common password, not the username.
  Passwords of existing accounts still work. The frontend sends the password in Base64, which is not a protection: only
  HTTPS protects it. The rules are checked on the decoded password (TBBUG-018).
- Session/token handling must avoid leaking identifiers in URLs or logs.
- Login limit (TB-24, `AttemptLimitService`): after 5 failed logins for the same username from the same IP address,
  this pair gets 429 `E037-too-many-login-attempts` for 15 minutes, also with the right password. Other addresses can
  still log in. A success, or 15 minutes without a failure, resets the counter. The counters are in memory: a restart
  clears them, and several backend instances would each have their own.
- Register limit: 10 attempts per IP address, successful or not, then 429 `E038-too-many-register-attempts` until 15
  minutes after the last one.
- Join limit: 3 attempts per player on the same grid, successful or not, then 429 `E039-too-many-join-attempts` until
  15 minutes after the last one. The player is the account, else the guest token, else the IP address. A player who
  already has an approved or pending participation is not counted. New anonymous players behind the same address (same
  Wi-Fi) share one counter: the 4th one must wait, or use an account.
- The IP address is the one of the connection. `X-Forwarded-For` is ignored by default, because a client can write
  anything in it. Behind a proxy, see [deployment.md](./deployment.md#reverse-proxy).
- A connection token expires after 30 days without use (`AccessService`). The last use is saved at most once per
  hour. Guest tokens do not expire: a guest has no password and would lose their games.
- The database only has the SHA-256 hash of the connection and guest tokens (`TokenHasher`). Never save or log a token.
- Failed and blocked logins are logged with the username and the address, never the password.

## Access control

- Any endpoint that mutates a `Grid`, its `Cell`s or its `Participation`s must verify the caller is the
  grid creator (or an approved participant, where applicable).
- Reading a grid (`GET /grids/{id}`) is limited to the grid creator and the approved participants (not pending,
  kicked or banned, `ParticipationService.canViewGrid`), otherwise 403 (TBBUG-007, TB-22). The grid answer has the invitation link
  (`shareURL`).
- Only the creator can edit a grid (`PUT /grids/{id}`, 403 `E014-creator-only`, decision 2026-12-22 #2).
- `PUT /grids/{id}` only accepts the ids of the cells of this grid (TBBUG-014). Never load an entity with an id of
  the request body without checking its parent.
- An archived grid is read-only: `PUT /grids/{id}` and `PUT /cells/{id}` answer 409 (TBBUG-010).
- Never return JPA entities: `User` has the password hash and the connection token. Use a DTO or a response
  map (the endpoint `GET /grids/{gridId}/users` was removed for this reason, TBBUG-009).
- Kick and ban (TB-22) are creator-only. A banned player can never join the grid again (403
  `E018-player-removed`). The ban is linked to the account or to the guest token: an anonymous player can get a new
  guest token by clearing the browser storage (see [participation.md](./participation.md#banned-players)).
- Administrative features (TB-16) are restricted to the admin account, not merely hidden from the UI: each endpoint of
  `AdminController` starts with `AccessService.resolveAdmin` (403 `E041-admin-only`). The admin account only comes from
  `TWOBINGO_ADMIN_USERNAME` and `TWOBINGO_ADMIN_PASSWORD` (`AdminAccountService`); no endpoint can create one.

## Input validation & injection prevention

- Validate and sanitize all user inputs server-side (grid names, cell content, pseudos).
- Texts are limited to the length of their column, and the grid size to 5 (`GridService`, `UserService`).
- A socket message is limited to 64 KB (`SocketIOConfig.MAX_PAYLOAD_BYTES`), and compression is
  off because the limit counts the compressed bytes.
- Use parameterized queries / JPA repositories (already the case) to avoid SQL injection.
- Escape user-provided content before rendering to avoid XSS in the frontend.

## Transport & configuration

- CORS is restricted to known frontend origins (TB-19). The list is the property `twobingo.cors.allowed-origins`
  (environment variable `TWOBINGO_CORS_ALLOWED_ORIGINS`, comma separated, exact origins, the default is the local
  development origins). A wildcard `*` stops the application at startup. `config/AllowedOrigins` reads the list:
  - REST: `SecurityConfig.corsConfigurationSource` allows only these origins. A request (or preflight) with
    another `Origin` header answers 403. The controllers have no `@CrossOrigin` any more.
  - Socket.io: `SocketIOConfig.originCheck` refuses the handshake when the `Origin` header is not in the list.
  - A request without an `Origin` header (not a browser page of another site) is not affected.
- Secrets (DB credentials, future JWT secrets) must be externalized via environment variables, never
  committed to the repository (see [deployment.md](./deployment.md)). The datasource reads `DB_URL`,
  `DB_USERNAME` and `DB_PASSWORD`; the values in `application.properties` are only defaults for local development.

## Known risks

Risks that are accepted for now. Check them again in later security reviews (TB-19).

| Priority | Risk | Decision |
|----------|------|----------|
| Low | A socket opened with a guest token keeps the guest identity after the guest's games are linked to an account (`POST /users/register` with `guestToken`). A kick or ban of this player searches the sockets by user id, so it does not find this socket: the socket stays in the grid room and still receives the grid events until it reconnects (the REST API already refuses the player). | Accepted, rare case (decision 2026-12-18 #2). Possible fix: update or close the sockets of the guest token when the games are linked. |

## OWASP Top 10 review (2026-12-22, TB-19)

Method: reading of the backend and frontend code, `npm audit`. No penetration test. The advisories of the Java
dependencies could not be scanned (advisory databases not reachable from the session), only the Spring Boot
release notes were searched.

| Category | Result | Findings |
|----------|--------|----------|
| Broken Access Control | Fixed | `PUT /grids/{id}` could take the cells of any grid ([TBBUG-014](../bugs/done/TBBUG-014_update-grid-takes-cells-of-other-grids.md)). The other endpoints check the creator or the participation. |
| Cryptographic Failures | Tracked | Passwords use BCrypt. The connection and guest tokens are hashed in the database (fixed by TB-24). HTTPS is not set up yet (hosting decision). |
| Injection | OK | JPA queries only. Vue escapes the texts, no `v-html`. |
| Insecure Design | Fixed, tracked | Input limits added (texts, grid size, number of cells, null values that made a grid unreadable). Login attempts are limited (TB-24). Register and join attempts are limited too. |
| Security Misconfiguration | Fixed, tracked | Socket messages of 100 MB were accepted before the token check: now 64 KB. The default settings were for development: H2 console, SQL parameters in the logs, stack traces. They are only in the `dev` profile since 2026-12-23 (TB-25). |
| Vulnerable Components | Fixed, tracked | Spring Boot 3.5.13 to 3.5.16, `ws` and `engine.io-client` updated. `vue-i18n` 10 upgraded to 11: `npm audit --omit=dev` reports nothing on 2026-12-23 (TB-25). On 2026-12-25, Tomcat, Netty, Jackson, the PostgreSQL driver and commons-lang3 are newer than the versions of Spring Boot 3.5.16 (`pom.xml`), which has no more open source updates. |
| Authentication Failures | Fixed, tracked | Weak passwords refused. Login without a password was an error 500, now 401. Token expiry and login limit added (TB-24). Register tells if a username exists (accepted: the user must choose another one). |
| Data Integrity Failures | OK | Lockfile used by `npm ci`, no deserialization of untrusted types. |
| Logging/Monitoring Failures | Fixed, tracked | Cell contents were printed with `System.out`: removed. Failed logins are logged with their source (TB-24). |
| Server-Side Request Forgery | OK | The backend sends no request to a URL given by a user. |

## Audit checklist (used by TB-19)

Use the OWASP Top 10 as the reference checklist when auditing the application:
Broken Access Control, Cryptographic Failures, Injection, Insecure Design, Security Misconfiguration,
Vulnerable Components, Authentication Failures, Data Integrity Failures, Logging/Monitoring Failures,
Server-Side Request Forgery.
