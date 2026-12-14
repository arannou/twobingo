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

# Acceptance criterias

- Backend and frontend compile, build and run without errors.
- Scheduled cleanup job runs periodically and logs its actions.
- Admin interface is only reachable by users with an admin role; non-admins get a 403.
- Admin can view candidates for cleanup and manually trigger the job.
