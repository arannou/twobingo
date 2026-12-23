# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

## As

An administrator

## I want

stale data (inactive users, old archived grids) to be automatically cleaned up, and a management interface
to review/trigger this cleanup

## So that

the database doesn't grow unbounded with abandoned content

# Functionnal details

Use `User.lastLoginAt` (see `TB-15_user-last-login.md`) and `Grid.isArchived`/`createdAt` (see
[database.md](../../../technical/database.md)) to identify stale data. A scheduled job performs automatic
cleanup (e.g. deleting grids archived for more than N months with no activity). A dedicated admin UI lets an
administrator review candidates before/after cleanup and trigger it manually. Access to this interface must
follow the "Access control" rules in [security.md](../../../technical/security.md) (admin role required,
enforced server-side).

## Admin account

Decision 2026-12-23: the username and the password of the admin account are environment variables.

| Variable | Content |
|----------|---------|
| `TWOBINGO_ADMIN_USERNAME` | Username of the admin account |
| `TWOBINGO_ADMIN_PASSWORD` | Password of the admin account |

- The automated tests use `admin` / `admin`, set in `application-test.properties` only.
- Nobody can become an admin with the registration or another endpoint.

Proposals, to confirm:

- There is no default value in `application.properties`: without both variables, there is no admin account.
- The admin password follows the same rules as the other passwords (TB-19), except in the tests: `admin` is refused
  elsewhere, and the application does not start.
- The password is never logged, and only its BCrypt hash is stored. Changing the variable and restarting changes it.
- If a normal user already has this username, the application does not start: this user must not become an admin.
- The variables are added to `.env.example` (without a real password), `docker-compose.yml` and `deployment.md`.

## Open questions

1. After how many months is an archived grid deleted? What is "no activity": no checked cell, no new player?
2. Are the inactive accounts deleted too? After how long, and what happens to the grids they created?
3. Does the automatic cleanup delete at once, or does the admin confirm the first runs?

# Acceptance criterias

- Backend and frontend compile, build and run without errors.
- Scheduled cleanup job runs periodically and logs its actions.
- Admin interface is only reachable by users with an admin role; non-admins get a 403.
- The admin account comes from `TWOBINGO_ADMIN_USERNAME` and `TWOBINGO_ADMIN_PASSWORD`. No password is in the repository,
  except the one of the tests.
- Admin can view candidates for cleanup and manually trigger the job.
