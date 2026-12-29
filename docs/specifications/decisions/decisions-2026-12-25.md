# 25 dec 2026

## Done

| Item | Result |
|------|--------|
| TB-16 cleanup and admin page | Old archived grids and inactive accounts are deleted every day. The admin account sees them on `/admin/cleanup` and can run the cleanup. In review. See [TB-16](../features/review/TB-16_auto-cleanup-admin.md). |
| TBBUG-018 | The rules of weak passwords work on the password typed by the user. See [TBBUG-018](../../bugs/done/TBBUG-018_weak-password-check-on-base64.md). |
| TBBUG-019, 020, 021 | "Create" could overwrite the last played grid; a grid could not be made smaller; a password with `€` blocked the login page. Fixed. See [bugs](../../bugs/README.md). |
| TB-25 (part): Java dependencies | Security fixes of Tomcat, Netty, Jackson, the PostgreSQL driver and commons-lang3. |

## Decisions

1. **TB-16: is archiving an activity of the grid?** Answer: no, archiving a grid does not reset its inactivity counter.

   **Applied:** only a checked cell and a new player count, as in the specification. A grid not played for 12 months is
   deleted by the next cleanup after it is archived.
2. **TB-16: existing grids.** Their last activity is not known: their 12 months start at the update of the database.
   Answer: yes.
3. **TB-16: warning.** Nobody is warned before a deletion, only the legal notice says it. Is it enough? Answer: yes.

## Decisions needed

1. **TB-25: Spring Boot 3.5** has no more open source updates; 3.5.16 is its last version. Plan the upgrade to Spring Boot 4
   before going online? It is a major upgrade, so it needs its own specification.
2. **TB-25: scan of the Java dependencies.** The advisory databases are blocked in the daily session. Can you turn on the
   Dependabot alerts (GitHub, Settings, Advanced Security)? It is free, and the daily session could then fix the findings.

Still open from [2026-12-24](./decisions-2026-12-24.md): the legal text and the placeholders of TB-17.
