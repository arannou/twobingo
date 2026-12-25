# 24 dec 2026

## Done

| Item | Result |
|------|--------|
| TB-17 about, legal, contact | Three pages, linked from a footer on every page. In review. See [TB-17](../features/review/TB-17_about-legal-contact.md). |
| TBBUG-017 | The "only created by me" filter of the dashboard works. See [TBBUG-017](../../bugs/done/TBBUG-017_owner-filter-does-nothing.md). |
| TB-26: backup | Daily copy of the Neon database, the last 7 are kept. See [backup.md](../../technical/backup.md). To set up with the accounts of the owner. |

## Decisions needed

1. **TB-17: legal text.** Please read the legal notice in French and in English, and approve it or give the changes. Is a
   name needed instead of "The publisher"?
2. **TB-17: placeholders.** Which contact address replaces `[CONTACT_EMAIL]`? What is the text for `[HOSTING_PROVIDER]`?
3. **Database hosting.** Neon free keeps only 6 hours of history. Another database? Answer: keep Neon free, with a daily
   copy.

   **Applied:** `deploy/backup/` and its [guide](../../technical/backup.md). The other databases are compared in the
   [hosting study](../../technical/hosting-study.md).
