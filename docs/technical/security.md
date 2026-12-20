# Security Guidelines

This document centralizes security requirements applicable to the whole application, as defined in
[requirements.md](../product/requirements.md) ("OWASP recommendations respected"). Feature specs that touch
security (`TB-14_password-encryption.md`, `TB-19_app-security-hardening.md`, `TB-16_auto-cleanup-admin.md`)
reference this file instead of repeating these rules.
See also `agents/instructions/security-and-owasp.instructions.md` for coding-time guidance used by the
agentic coding assistant.

## Authentication & credentials

- Passwords must never be stored in plain text. Use a strong, salted hashing algorithm (e.g. BCrypt).
- Reject weak passwords at registration (minimum length, no common passwords).
- Session/token handling must avoid leaking identifiers in URLs or logs.

## Access control

- Any endpoint that mutates a `Grid`, its `Cell`s or its `Participation`s must verify the caller is the
  grid creator (or an approved participant, where applicable).
- Reading a grid (`GET /grids/{id}`) is limited to the grid creator and the approved participants (not pending,
  kicked or banned, `ParticipationService.canViewGrid`), otherwise 403 (TBBUG-007, TB-22). The grid answer has the invitation link
  (`shareURL`).
- An archived grid is read-only: `PUT /grids/{id}` and `PUT /cells/{id}` answer 409 (TBBUG-010).
- Never return JPA entities: `User` has the password hash and the connection token. Use a DTO or a response
  map (the endpoint `GET /grids/{gridId}/users` was removed for this reason, TBBUG-009).
- Kick and ban (TB-22) are creator-only. A banned player can never join the grid again (403
  `E018-player-removed`). The ban is linked to the account or to the guest token: an anonymous player can get a new
  guest token by clearing the browser storage (see [participation.md](./participation.md#banned-players)).
- Administrative features (see `TB-16_auto-cleanup-admin.md`) must be restricted to an admin role, not
  merely hidden from the UI.

## Input validation & injection prevention

- Validate and sanitize all user inputs server-side (grid names, cell content, pseudos).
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

## Audit checklist (used by TB-19)

Use the OWASP Top 10 as the reference checklist when auditing the application:
Broken Access Control, Cryptographic Failures, Injection, Insecure Design, Security Misconfiguration,
Vulnerable Components, Authentication Failures, Data Integrity Failures, Logging/Monitoring Failures,
Server-Side Request Forgery.
