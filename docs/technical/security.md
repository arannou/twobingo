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
- Reading a grid (`GET /grids/{id}`) is limited to the grid creator and the participants who are not kicked
  (`ParticipationService.canViewGrid`), otherwise 403 (TBBUG-007). The grid answer has the invitation link
  (`shareURL`).
- An archived grid is read-only: `PUT /grids/{id}` and `PUT /cells/{id}` answer 409 (TBBUG-010).
- Never return JPA entities: `User` has the password hash and the connection token. Use a DTO or a response
  map (the endpoint `GET /grids/{gridId}/users` was removed for this reason, TBBUG-009).
- Administrative features (see `TB-16_auto-cleanup-admin.md`) must be restricted to an admin role, not
  merely hidden from the UI.

## Input validation & injection prevention

- Validate and sanitize all user inputs server-side (grid names, cell content, pseudos).
- Use parameterized queries / JPA repositories (already the case) to avoid SQL injection.
- Escape user-provided content before rendering to avoid XSS in the frontend.

## Transport & configuration

- CORS must be restricted to known frontend origins in production (see
  [NOTIFICATIONCENTER.md](../../NOTIFICATIONCENTER.md) current `*` configuration, to be tightened).
- Secrets (DB credentials, future JWT secrets) must be externalized via environment variables, never
  committed to the repository (see [deployment.md](./deployment.md)).

## Audit checklist (used by TB-19)

Use the OWASP Top 10 as the reference checklist when auditing the application:
Broken Access Control, Cryptographic Failures, Injection, Insecure Design, Security Misconfiguration,
Vulnerable Components, Authentication Failures, Data Integrity Failures, Logging/Monitoring Failures,
Server-Side Request Forgery.
