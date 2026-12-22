# Description

**Priority**: To decide (proposed: medium, before a public deployment)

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

To decide: the limits (attempts, delay), the token lifetime, and what happens to guest tokens.

# Acceptance criterias

- Too many failed logins from the same source or for the same username answer 429 for a limited time.
- An expired token answers 401 `E001-invalid-token`.
- The database only has hashes of the tokens. Existing sessions are migrated or closed.
- Failed logins are logged with their source, without the password.
