# Database

## Schema migrations (Liquibase)

The schema is managed by Liquibase: [db.changelog-master.yaml](../../src/main/resources/db/changelog/db.changelog-master.yaml).
It runs at startup, before Hibernate, which only checks the schema (`spring.jpa.hibernate.ddl-auto=validate`).
Tests use the same changelog on H2.

- To change the schema: add a new changeset at the end. Never change a changeset that already ran.
- Changesets `001-*` describe the schema created by Hibernate before Liquibase. On an existing database the tables
  are there: their precondition marks them as run without doing anything. Changesets `002-*` add the TB-07 columns
  (also skipped if Hibernate already added them) and fill old rows (`join_mode = OPEN`, a random `share_url`,
  `status` from the old `is_approved` column). This replaces the former `LegacyDataMigration` startup class.
- `003-*`: `participation.guest_token` (TB-10).
- `004-*`: drops the old `participation.is_approved` column, if it exists (decision 2026-12-14). It runs after the
  `002-*` backfill, so the old values are already copied to `status`.
- `005-*`: hashes with BCrypt the passwords that are still in plain text (TB-14). The first versions of the application
  saved passwords without hashing them. This is a Java change, `com.twobingo.db.HashPlainTextPasswords`: it does not
  change a password that is already a BCrypt hash, and it logs only the number of hashed passwords.
- `006-*`: `useraccount.last_login_at` (TB-15).
- `007-*`: `participation.pseudo_key` and the unique constraint `uk_participation_grid_pseudo_key` (TBBUG-013).
- `008-*`: the token columns become `connection_token_hash` and `guest_token_hash`, and
  `com.twobingo.db.HashTokens` replaces the tokens by their SHA-256 hash (TB-24). Open sessions and guest games still
  work. Adds `connection_token_used_at`. An older version of the application cannot run on the database after this:
  make a backup before the update.
- `009-*`: `grid.cell_order` (TB-20). The existing grids get `FIXED`.
- `010-*`: `useraccount.is_admin`, `grid.last_activity_at` and the table `cleanup_run` (TB-16). The last activity of the
  existing grids is the date of the migration.
- `011-*`: unique constraint `uk_useraccount_username` (TBBUG-026). Of the accounts with the same username, the oldest
  keeps it and the others become `<username>#<id>`.

## Tables

### Grid
- `id` — primary key
- `name` — grid name
- `description` — grid description
- `size` — size of the grid
- `style` — display style
- `color` — grid color
- `isArchived` — archive status
- `creator_id` — reference to the `User` who created the grid
- `createdAt` — creation timestamp
- `joinMode` — `OPEN` | `APPROVAL`, how players join the grid (see [participation.md](./participation.md))
- `cellOrder` — `FIXED` | `RANDOM`, order of the cells for the players (TB-20, see
  [participation.md](./participation.md#order-of-the-cells)). The random order itself is not stored.
- `shareURL` — random UUID used for invitations
- `lastActivityAt` — creation, last checked cell or new player (TB-16). Archiving does not change it. Only
  `GridRepository.updateLastActivityAt` changes it
### User
- `id` — primary key
- `username` — user name, unique (`uk_useraccount_username`), upper and lower case are different
- `avatarImagePath` — optional avatar path
- `password` — BCrypt hash of the password, never the plain text (TB-14)
- `createdAt` — creation timestamp
- `lastLoginAt` — date of the last successful login, `null` if the user never logged in (TB-15). Registration
  does not set it. Used to find inactive accounts (TB-16)
- `connectionTokenHash` — SHA-256 hash of the session token, `null` when logged out (TB-24)
- `connectionTokenUsedAt` — last use of the token: it expires 30 days later (TB-24). Kept after a logout, as the last
  activity of the account (TB-16)
- `isAdmin` — the admin account, only set by `AdminAccountService` (TB-16)
### Cell
- `id` — primary key
- `grid_id` — reference to the grid
- `content` — cell text
- `isChecked` — whether the cell is marked
- `createdAt` — creation timestamp
### Participation
- `id` — primary key
- `grid` — grid reference
- `user` — user reference
- `pseudo` — participant pseudonym
- `pseudo_key` — `lower(trim(pseudo))`, set by the entity before each insert and update. Unique with `grid_id`
  (`uk_participation_grid_pseudo_key`): a pseudo is used only once in a grid, case ignored. H2 has no index on an
  expression, so the key is a normal column. Old duplicates found by the migration keep their pseudo, but their key
  becomes `<key>#<id>` (only the oldest keeps the plain key).
- `color` — participant color
- `status` — `PENDING` | `APPROVED` | `KICKED` | `BANNED`, stored as text in a `VARCHAR(20)` column, no database
  constraint on the values (see [participation.md](./participation.md#moderation) for the transitions; replaces the former `isApproved` boolean; the old
  `is_approved` column is dropped by changeset `004-drop-participation-is-approved`)
- `guestTokenHash` — SHA-256 hash of the secret of the browser of an anonymous player (TB-24), null for registered users (TB-10)
- `createdAt` — creation timestamp
### CleanupRun
One row per run of the cleanup (TB-16).
- `id` — primary key
- `runAt` — date of the run
- `isAutomatic` — `true` for the daily job, `false` when the admin started it
- `deletedGrids`, `deletedAccounts`, `failures` — result of the run
