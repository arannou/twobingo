# 25 dec 2026

## Done

| Item | Result |
|------|--------|
| TB-16 cleanup and admin page | Old archived grids and inactive accounts are deleted every day. The admin account sees them on `/admin/cleanup` and can run the cleanup. In review. See [TB-16](../features/review/TB-16_auto-cleanup-admin.md). |
| TBBUG-018 | The rules of weak passwords work on the password typed by the user. See [TBBUG-018](../../bugs/done/TBBUG-018_weak-password-check-on-base64.md). |

## Choices to confirm

These choices were not in the specification. Each one keeps the data longer, because a deletion is permanent.

1. **Archiving is an activity.** The specification only counts a checked cell and a new player. Then a grid not played for
   13 months would be deleted the night after its creator archives it. Now the 12 months start at the earliest when the
   grid is archived (or restored). OK?
2. **Existing grids.** Their last activity is not known: their 12 months start at the update of the database. OK?
3. **Warning.** Nobody is warned before the deletion of an account or an archived grid (there is no email address). The
   legal notice says it. Is it enough?

## Decisions needed

Still open from [2026-12-24](./decisions-2026-12-24.md): the legal text and the placeholders of TB-17.
