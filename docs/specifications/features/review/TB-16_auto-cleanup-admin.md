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
cleanup (see "Cleanup rules"). A dedicated admin UI lets an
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

Confirmed on 2026-12-23:

- There is no default value in `application.properties`: without both variables, there is no admin account.
- The admin password follows the same rules as the other passwords (TB-19), except in the tests: `admin` is refused
  elsewhere, and the application does not start.
- The password is never logged, and only its BCrypt hash is stored. Changing the variable and restarting changes it.
- If a normal user already has this username, the application does not start: this user must not become an admin.
- The variables are added to `.env.example` (without a real password), `docker-compose.yml` and `deployment.md`.

## Cleanup rules

Decisions 2026-12-23:

- An **archived grid** is deleted after **12 months** without activity (no checked cell, no new player).
- An **account** is deleted after **2 years** of inactivity. The last activity is the most recent of `lastLoginAt`,
  `connectionTokenUsedAt` and `createdAt`: a user with a long session does not log in again, and a user who never logged
  in has no `lastLoginAt`.
- The cleanup is **automatic by default**. `TWOBINGO_CLEANUP_ENABLED` (default `true`) turns it off; the admin can still
  run it from the interface.
- The admin account is never deleted by the cleanup.
- When an account is deleted, **all the grids it created are deleted**, also when other players use them.
- A player who has one of these grids open gets a notification that it was deleted, and goes back to the home page. The
  `grid:deleted` event (TB-04, TB-09) already does this. Its text says "deleted by its creator": use a neutral text, or a
  different one for the cleanup.
- The participations of the deleted account in the grids of other users are deleted too; these grids stay.

The date of the last activity of a grid is not stored today: it needs a new column.

If the backend is hosted on a service that stops when nobody uses it (see
[hosting-study.md](../../../technical/hosting-study.md)), a job at a fixed hour never runs: the cleanup must also run at
start, at most once per day.

# Implementation (2026-12-25)

| Part | Where |
|------|-------|
| Rules and deletions | `CleanupService`. One transaction per grid or account; the rule is checked again, with a lock, just before the deletion |
| Every day at 4:00 (time of the server), and at start | `CleanupScheduler`. One automatic run per day, saved in the table `cleanup_run` |
| Last activity of a grid | `grid.last_activity_at`: creation, checked cell, player who joins or is approved. Not the archiving (decision 2026-12-25) |
| Admin account | `AdminAccountService`, before the application accepts requests |
| API | `GET` and `POST /api/twobingo/admin/cleanup`, 403 `E041-admin-only` |
| Page | `/admin/cleanup`, linked in the user menu of the admin |

Without the two variables, or with another username, the old admin account cannot log in any more. It stays in the database.

# Acceptance criterias

- Backend and frontend compile, build and run without errors.
- Scheduled cleanup job runs periodically and logs its actions. It does nothing when `TWOBINGO_CLEANUP_ENABLED=false`.
- Archived grids are deleted after 12 months without activity, and accounts after 2 years.
- Deleting an account deletes the grids it created. A player who has one of them open is notified and redirected to the
  home page.
- The application does not start with a weak admin password, or when a normal user already has the admin username.
- Admin interface is only reachable by users with an admin role; non-admins get a 403.
- The admin account comes from `TWOBINGO_ADMIN_USERNAME` and `TWOBINGO_ADMIN_PASSWORD`. No password is in the repository,
  except the one of the tests.
- Admin can view candidates for cleanup and manually trigger the job.
