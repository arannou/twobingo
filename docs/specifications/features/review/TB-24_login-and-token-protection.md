# Description

**Priority**: High: must be done before the public deployment (decision 2026-12-22 #3)

## As

A registered user

## I want

my account and my session to be protected against password guessing and stolen tokens

## So that

nobody else can use my account

# Functionnal details

Findings of the OWASP review of 2026-12-22 (see [security.md](../../../technical/security.md)):

- `POST /users/login`, `POST /users/register` and `POST /join/{shareURL}` have no limit of attempts.
- The connection token never expires. It changes only at the next login or logout.
- The connection tokens and the guest tokens are stored in plain text in the database.
- A failed login is logged without its source, so an attack is hard to see.

Decisions (2026-12-22 #3):

- **Login limit** (5 since the decision 2026-12-23, it was 10): after 5 failed logins for the same username from the same IP address, this pair is blocked for
  15 minutes. The username is not blocked for other addresses, so nobody can lock out another user on purpose.
- **Register limit** (2026-12-23): 10 attempts from the same IP address, then blocked for 15 minutes.
- **Join limit** (2026-12-23): 3 attempts to join the same grid, then blocked for 15 minutes.
- **Token lifetime**: a connection token expires after 30 days without use. Each use extends it.
- **Guest tokens do not expire**: a guest has no password, so they would lose their games.

Technical note: behind a reverse proxy (nginx, Caddy), the IP address must come from a trusted proxy header only. A
client must not be able to choose it.

# Acceptance criterias

- After 5 failed logins for the same username and IP address, the login answers 429 for 15 minutes, also with the
  right password. The same username can still log in from another address.
- A successful login resets the counter.
- The 11th registration from the same address answers 429, also when the others succeeded.
- The 4th attempt of a player to join the same grid answers 429. A player who is already in the grid is not concerned.
- A connection token that was not used for 30 days answers 401 `E001-invalid-token`. A guest token never expires.
- The database only has hashes of the tokens. Existing sessions are migrated or closed.
- Failed logins are logged with their source, without the password.
