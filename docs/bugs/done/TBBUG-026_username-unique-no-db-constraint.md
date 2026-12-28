# TBBUG-026 Two accounts can get the same username

**Status**: Fixed (2026-12-28)

## Found
Reading of the backend code on 2026-12-28. Same cause as [TBBUG-013](./TBBUG-013_pseudo-unique-no-db-constraint.md).

## Problem
`UserService.createUser` looked for the username, then saved the account. The database had no unique constraint on
`useraccount.username`. Registrations sent at the same moment could all pass the check. Then the login found several
accounts and answered an error 500: nobody could log in with this username any more.

## Steps
1. Send `POST /users/register` 4 times at the same moment, with the same username.
2. Result: four accounts. The login answers 500. Expected: one account, and `E009-username-used` for the others.

## Fix
- Changeset `011-useraccount-username-unique`: unique constraint `uk_useraccount_username`. If there are already
  duplicates, the oldest account keeps its username, and the others become `<username>#<id>`.
- `UserService.createUser` answers like for a used username when the insert breaks this constraint.
