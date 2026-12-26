# Error codes

Decision 2026-12-14 #5: the backend sends a code with each error, and the frontend translates it.

## Error body

All errors of the REST API have the same JSON body:

```json
{ "code": "E005-pseudo-used", "message": "This pseudo is already used in this grid, please choose another one" }
```

- `code` has the format `E###-kebab-name`. It never changes once it is used, because the frontend uses it.
- `message` is an English text for developers and logs. Do not show it to the players when a translation exists.

## Backend

- `ErrorCode` (`com.twobingo.exceptions`) lists the codes, with their HTTP status and English message.
- The services throw `AuthException`, `ForbiddenException`, `NotFoundException`, `ConflictException` or
  `ValidationException` with an `ErrorCode`. They all extend `TwobingoException`.
- `GlobalExceptionHandler` (a `@RestControllerAdvice` that extends `ResponseEntityExceptionHandler`) builds the
  error body and logs the error. The HTTP status comes from the `ErrorCode`.
- A missing or unknown token is refused by Spring Security before the controller: `SecurityConfig` sends the same
  body with `E001-invalid-token`.
- To add an error: add a value to `ErrorCode` with the next free number, then add its text in the `errors`
  section of `frontend/src/locales/en-US.json` and `fr-FR.json`. A frontend test checks that every code is translated.

## Frontend

- `services/apiError.js` reads the error body. The thrown `Error` has `code`, `status`, and a translated `message`.
- The text comes from the `errors` section of the locale files, in the language chosen in the app. Without a
  translation, the backend message is used, then the generic text `errors.generic`.
- An answer without a code (plain text) keeps the old message: `<action failed>: <text>`.

## List of codes

| Code | Status | Meaning |
|------|--------|---------|
| `E000-internal-error` | 500 | Unexpected error on the server (a bug). The details are only in the server log. |
| `E001-invalid-token` | 401 | The token is missing, unknown, or a connection token not used for 30 days (TB-24). The frontend then forgets the token it sent; for an account token, the page also goes back to the guest state (TBBUG-022). |
| `E002-account-required` | 401 | A guest (anonymous player) tries an action that needs an account. |
| `E003-invalid-credentials` | 401 | Wrong username or password at login. |
| `E004-pseudo-required` | 400 | Join without a pseudo. |
| `E005-pseudo-used` | 409 | The pseudo is already used in this grid. |
| `E006-pseudo-too-long` | 400 | The pseudo has more than 100 characters. |
| `E007-username-required` | 400 | Register without a username. |
| `E008-password-required` | 400 | Register without a password. |
| `E009-username-used` | 400 | Register with a username that already exists. |
| `E010-grid-not-found` | 404 | No grid with this id. |
| `E011-cell-not-found` | 404 | No cell with this id, or the cell is not in the updated grid (TBBUG-014). |
| `E012-participation-not-found` | 404 | No participation with this id in this grid. |
| `E013-invitation-not-found` | 404 | No grid for this invitation link. |
| `E014-creator-only` | 403 | Only the grid creator can do this (edit, archive, join mode, delete, approve, reject, kick, ban). |
| `E015-approved-participant-only` | 403 | Only approved participants can do this (check cells, see participants). |
| `E016-grid-not-visible` | 403 | A guest opens a grid that they did not join. |
| `E017-grid-archived` | 403 | Join an archived grid. |
| `E018-player-removed` | 403 | A banned player tries to join the grid again (TB-22, decision 2026-12-18 #1). A kicked player can join again. |
| `E019-grid-read-only` | 409 | Check a cell of an archived grid. |
| `E020-participation-not-pending` | 409 | Approve or reject a participation that is not pending. |
| `E021-grid-name-required` | 400 | Grid without a name. |
| `E022-grid-size-invalid` | 400 | Grid size is missing, not positive, or more than 5 (TB-19). |
| `E023-cells-required` | 400 | Grid without cells. |
| `E024-too-many-cells` | 400 | More cells than size × size. |
| `E025-cell-content-required` | 400 | All cells are empty. |
| `E026-join-mode-invalid` | 400 | Join mode is not `OPEN` or `APPROVAL`. |
| `E027-invalid-id` | 400 | Id in the URL is zero or negative. |
| `E028-invalid-request` | 4xx | Request refused by Spring (bad JSON, missing header, wrong method...). The status is the one given by Spring. |
| `E029-creator-not-kickable` | 409 | The creator tries to kick or ban their own participation (TB-22). |
| `E030-participation-not-approved` | 409 | Kick a participation that is not approved: a pending request (reject it instead), a player already kicked, or a banned player (TB-22). |
| `E031-kick-needs-approval-mode` | 409 | Kick a player when the grid is in `OPEN` mode: ban the player instead, or switch to `APPROVAL` mode (TB-22). |
| `E032-participation-already-banned` | 409 | Ban a player who is already banned (TB-22). |
| `E033-grid-not-full` | 409 | Check a cell of a grid with empty cells: less than size × size cells with a content (decision 2026-12-19 #2). The grid can still be saved; it can be played once the creator fills all the cells. |
| `E034-text-too-long` | 400 | A text does not fit in its column: username (255), grid name (255), description (1000), theme (100), color (50) or cell content (1000) (TB-19). |
| `E035-password-too-weak` | 400 | Register with a password of less than 8 characters, a very common password, or the username (TB-19). |
| `E036-password-too-long` | 400 | Register with a password of more than 72 bytes in UTF-8 (the BCrypt limit) (TB-19). |
| `E037-too-many-login-attempts` | 429 | Login after 5 failed logins for the same username from the same IP address. It ends 15 minutes after the last failure (TB-24). |
| `E038-too-many-register-attempts` | 429 | Register after 10 attempts from the same IP address. It ends 15 minutes after the last accepted attempt (TB-24). |
| `E039-too-many-join-attempts` | 429 | Join the same grid after 3 attempts of the same player. It ends 15 minutes after the last accepted attempt (TB-24). |
| `E040-cell-order-locked` | 409 | Change the cell order of a grid, or the size of a random grid, when at least one cell is checked (TB-20). |
| `E041-admin-only` | 403 | A user or a guest calls an administration endpoint (TB-16). |

The Socket.io connection is not concerned: a refused socket still receives `connect_error` with the message
`Unauthorized` (see `NOTIFICATIONCENTER.md`).
