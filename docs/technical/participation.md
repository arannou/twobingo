# Participation & Join Workflow

This document centralizes how users (registered or not) join and participate in a grid game.
It is referenced by all feature specs dealing with participants, join settings or moderation,
to avoid repeating this logic in each spec.

## Entity

See `Participation` entity in [database.md](./database.md). Key fields reused below:
- `grid` — the joined grid
- `user` — nullable reference to a registered `User` (null for anonymous/unregistered players)
- `pseudo` — display name, always required (even for registered users, it can differ from `username`).
  Unique in a grid, case ignored (TB-10)
- `guestTokenHash` — hash of the secret of the browser of an anonymous player (TB-10, TB-24); null for registered users
- `color` — participant color on the grid
- `status` — PENDING | APPROVED | KICKED | BANNED = whether the creator approved this participation, removed it
  for now (kick) or removed it forever (ban), see [Moderation](#moderation) (TB-22)

## Join modes

A grid has a `joinMode`, configured by its creator (see `TB-07_grid-join-settings.md`):
- **OPEN (link)**: anyone with the grid link can join immediately, `status` is set to `APPROVED` automatically.
- **APPROVAL**: joining creates a `Participation` with `status = PENDING`. The player cannot see/check cells
  until the creator approves the request. The creator can see list of pending requests in the Participant tab of their grid dashboard.

## Order of the cells

A grid has a `cellOrder`, chosen by its creator in the grid editor (TB-20):
- **FIXED** (default): all the players see the cells in the order of the editor.
- **RANDOM**: each player, creator included, has their own order in the play page. The editor keeps the fixed order.

The backend computes the order from the id of the `Participation` (`CellShuffler`), so it is the same after a reload, on
another device and when a guest creates an account. `GET /grids/{id}` and `GET /grids/user` send it as `displayOrder`:
the first place shows the cell whose `position` is the first value, and so on. It is `null` for a fixed grid. Editing the
text of a cell does not change the order; changing the size of the grid does.

`cellOrder` is sent with `POST /grids` and `PUT /grids/{id}`. If it is missing, an update keeps the current value. An
unknown value answers 400.

When a game is started (at least one cell is checked), the cells do not move any more (decision 2026-12-23): changing
the `cellOrder`, or the size of a random grid, answers 409 `E040-cell-order-locked`. The rest can still be edited.

## Joining protocol

Joining a grid needs a link, in any `joinMode`. The link has format http://<baseURL>/join/<shareURL>
Navigating to this link displays a page where the invited user can either login, create an account or join anonymously with just a pseudo. In any case, the shareURL is kept in memory to continue the invitation.
After login or register, the user opens the link again to join (decision of 2026-12-03).
The suggested pseudo is the username (or the last pseudo of the anonymous player); it can be changed.
If the pseudo is already used in the grid, the join is refused (409) and the player picks another one.
The database also has a unique constraint on the pseudo (case ignored), so two players who send the same pseudo at
the same moment cannot both be saved: the second one also gets 409 `E005-pseudo-used` (TBBUG-013).
An archived grid cannot be joined (403), played or edited (409).
Then, if the `joinMode` is open, the participation is directly approved and invited user is redirected to the grid player.
If the `joinMode` is by approval, the screen displays the status of participation = PENDING. Until the approval, the
player cannot open the grid (403) nor receive its real-time events: the dashboard (`GET /grids/user`) lists the grid
with `participationStatus: PENDING`, without its cells, and shows a "Pending" badge instead of the Play button (TBBUG-008). Once the Participation is approved, the user need to refresh its browser and will be redirected to the grid player.

## Anonymous / unregistered users (TB-10)

Per [specifications.md](../specifications/specifications.md), joining a game only requires a `pseudo`,
no account is needed. In that case `Participation.user` is `null`. Anonymous participants:
- Can play (check/un-check cells) like registered participants, once approved if required.
- Cannot create, edit, archive, delete or own a grid.

### Guest token

- `POST /join/{shareURL}` is public. Without `Authorization` header, the backend creates the participation with
  a new random `guestToken` (UUID) and returns it in the answer (`guestToken` field). The database only has its hash (TB-24). A guest token never expires.
- The frontend keeps it in localStorage (`twobingo:guestToken`, with the last pseudo in `twobingo:guestPseudo`,
  see `frontend/src/services/guestSession.js`). It sends it as `Authorization: Bearer <guestToken>` when there is
  no account token, also for its next joins: all anonymous games of a browser share one guest token.
- `AccessService` resolves a token to a `Requester`: a registered user (connection token) or a guest (guest token).
  `SecurityConfig` accepts both kinds of token. Endpoints that need an account answer 401 to a guest token.
- A guest can only see its own grids: `GET /grids/{id}` uses `ParticipationService.canViewGrid` (for every
  requester, registered or not, since TBBUG-007; creator or approved participants only since TBBUG-008), `GET /grids/user` lists the grids of its guest token,
  `PUT /cells/{id}` needs an approved participation.
- The guest token is never in the participants list (`Participation.toResponseMap` has only `anonymous: true`).
- A guest token stops being valid when no participation has it any more: the creator rejected the request, deleted
  the grid, or the games were linked to an account. `POST /join/{shareURL}` handles an unknown token like no token
  (a new guest token is created). The other endpoints answer 401 `Invalid token`, and the frontend (`api.js`
  `authFetch`) then removes the refused token from localStorage. A refused account token never removes the guest token.
- When the browser has an account token and a guest token, a join sends the first one in the header and the second one in
  the body (`guestToken`). The backend uses the body only if the account session is ended: the player then keeps the same
  guest token, and their older games (TBBUG-028).

### Link to an account

Linking past anonymous participations to a newly created account is in scope with TB-10 (it was out of scope before).
Ownership is proved by the **same pseudo**, inside the games of the same browser:
- `POST /users/register` accepts optional `guestToken` and `pseudo` (`RegisterRequest` DTO).
- `ParticipationService.linkGuestParticipations` sets the new user on each participation of this guest token
  whose pseudo is the given one (case ignored), and removes its guest token. Games with another pseudo stay
  anonymous. A grid where the user already participates is skipped.
- The answer has `linkedParticipations`, the number of linked games. Each linked grid gets a `grid:updated` event.
- Creating the account and linking are one transaction (`UserService.registerUser`, TBBUG-011): if linking fails,
  the account is not created, and the user can try again with the same username. The `grid:updated` events are
  sent only after the commit (`GridSyncService` waits for the end of an active transaction).

Known risk (low priority, decision 2026-12-18 #2): a socket opened with the guest token keeps the guest identity
after the link. A kick or ban of this player does not find this socket until it reconnects. See
[security.md](./security.md#known-risks).

Note: only the games of the browser's guest token are linked, not every anonymous participation with that pseudo
in the database; otherwise anybody could take the games of another anonymous player who used the same pseudo.

## Moderation

The grid creator has two actions to remove a player (decision 2026-12-18 #1, see `TB-22_kick-player.md`):

| | Kick ("Remove") | Ban |
|---|---|---|
| Endpoint | `PUT /grids/{gridId}/participations/{participationId}/kick` | `PUT /grids/{gridId}/participations/{participationId}/ban` |
| Service | `ParticipationService.kick` | `ParticipationService.ban` |
| Join mode | `APPROVAL` only (409 `E031-kick-needs-approval-mode` in `OPEN` mode) | `OPEN` and `APPROVAL` |
| Allowed on | `APPROVED` (409 `E030-participation-not-approved` otherwise) | `APPROVED`, `PENDING`, `KICKED` (409 `E032-participation-already-banned` if already `BANNED`) |
| New status | `KICKED` | `BANNED` |
| Socket event to the player | `grid:kicked` `{ gridId }` | `grid:banned` `{ gridId }` |
| Dashboard badge | "Removed" | "Banned" |
| Join again | Yes: the player asks again and must be approved (see below) | Never: 403 `E018-player-removed` |

Common rules for both actions:
- Creator only (403 `E014-creator-only`). The creator cannot kick or ban themselves (409 `E029-creator-not-kickable`).
  Unknown grid: 404 `E010-grid-not-found`; unknown participation, or participation of another grid:
  404 `E012-participation-not-found`. Both also work on an archived grid, like approve.
- The participation is kept (not deleted), with its new status. The player cannot see the grid, check cells, see
  the participants nor join the grid room any more (`canViewGrid` is false). They are not in the participants lists.
  The dashboard (`GET /grids/user`) lists the grid with its `participationStatus` and without its cells.
- The sockets of the player (same user id, or same guest token, read from the `Requester` stored on the socket)
  receive `grid:kicked` or `grid:banned` `{ gridId }` and leave the room `grid:{gridId}` (decision 2026-12-14 #3,
  `GridSyncService.removePlayerFromGrid`). The room then receives `grid:updated`.
- `kick` and `ban` are not `@Transactional`: the participation is saved first, then the player event is sent at
  once. `grid:updated` goes through `GridSyncService.emit`, which also sends at once outside a transaction.

Why kick needs `APPROVAL` mode: in `OPEN` mode a kicked player could open the link again and play at once, so the
kick would not keep them out. In `OPEN` mode the creator bans the player, or switches the grid to `APPROVAL` first.

### Join again after a kick

A kicked player can open the invitation link again (`ParticipationService.joinGrid`). The same participation is
used again (same pseudo and color, the new pseudo is ignored), and its status **follows the current join mode**:
- `APPROVAL` (the normal case, a kick needs this mode): `PENDING`, the creator must approve the player again.
- `OPEN`: the creator switched the grid to `OPEN` mode after the kick. The player is `APPROVED` at once, like any
  new player in `OPEN` mode. Switching to `OPEN` already approves all pending requests, so this rule is consistent:
  `OPEN` mode means "everybody with the link, except banned players".

An archived grid cannot be joined again (403 `E017-grid-archived`).

### Banned players

A banned participation stays `BANNED` forever: `joinGrid` always answers 403 `E018-player-removed`, in both join
modes, and the creator cannot approve (409 `E020`) or kick (409 `E030`) it. There is no "unban" action for now.
The ban is linked to the participation: the user account, or the guest token of the browser. An anonymous player
who clears the browser storage gets a new guest token and can join again with another pseudo (the old pseudo is
still used by the banned participation, so it is refused with 409 `E005-pseudo-used`).

### Status transitions

| From \ Action | join (APPROVAL) | join (OPEN) | approve | reject | switch to OPEN | kick | ban |
|---|---|---|---|---|---|---|---|
| (none) | `PENDING` | `APPROVED` | | | | | |
| `PENDING` | stays | stays | `APPROVED` | deleted | `APPROVED` | 409 | `BANNED` |
| `APPROVED` | stays | stays | 409 | 409 | stays | `KICKED` (APPROVAL only) | `BANNED` |
| `KICKED` | `PENDING` | `APPROVED` | 409 | 409 | stays | 409 | `BANNED` |
| `BANNED` | 403 | 403 | 409 | 409 | stays | 409 | 409 |

```
            join (APPROVAL)
   (none) -----------------> PENDING ---- reject ----> (deleted)
     |                          |
     | join (OPEN)              | approve, or switch to OPEN
     v                          v
   APPROVED <-------------------+
     |    ^
     |    | join again in OPEN mode
     |    |
     | kick (APPROVAL mode only)
     v    |
   KICKED +---- join again in APPROVAL mode ----> PENDING

   PENDING, APPROVED or KICKED ---- ban ----> BANNED  (final: join refused, 403 E018)
```

## Real-time events summary

Join, approve, reject, kick, ban, link and grid changes emit `grid:updated` `{ gridId }` to the grid room; deleting a
grid emits `grid:deleted` `{ gridId }` (TB-09). Kicking or banning a player also sends `grid:kicked` or `grid:banned`
`{ gridId }` to the sockets of this player only, and removes these sockets from the room (TB-22). Sockets are authenticated with the account token or the guest token,
and only users who can view a grid can join its room. See [NOTIFICATIONCENTER.md](../../NOTIFICATIONCENTER.md).
