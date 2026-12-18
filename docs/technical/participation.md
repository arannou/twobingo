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
- `guestToken` — secret of the browser of an anonymous player (TB-10); null for registered users
- `color` — participant color on the grid
- `status` — PENDING | APPROVED | KICKED = whether the creator approved this participation, or removed it (TB-22)

## Join modes

A grid has a `joinMode`, configured by its creator (see `TB-07_grid-join-settings.md`):
- **OPEN (link)**: anyone with the grid link can join immediately, `status` is set to `APPROVED` automatically.
- **APPROVAL**: joining creates a `Participation` with `status = PENDING`. The player cannot see/check cells
  until the creator approves the request. The creator can see list of pending requests in the Participant tab of their grid dashboard.

## Joining protocol

Joining a grid needs a link, in any `joinMode`. The link has format http://<baseURL>/join/<shareURL>
Navigating to this link displays a page where the invited user can either login, create an account or join anonymously with just a pseudo. In any case, the shareURL is kept in memory to continue the invitation.
After login or register, the user opens the link again to join (decision of 2026-12-03).
The suggested pseudo is the username (or the last pseudo of the anonymous player); it can be changed.
If the pseudo is already used in the grid, the join is refused (409) and the player picks another one.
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
  a new random `guestToken` (UUID) and returns it in the answer (`guestToken` field), only this one time.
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
  `authFetch`) then removes the guest token from localStorage. A refused account token never removes it.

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

Note: only the games of the browser's guest token are linked, not every anonymous participation with that pseudo
in the database; otherwise anybody could take the games of another anonymous player who used the same pseudo.

## Moderation

The grid creator can remove (kick) an approved participant at any time (see `TB-22_kick-player.md`):
`PUT /grids/{gridId}/participations/{participationId}/kick`, `ParticipationService.kick`.
- Creator only (403 `E014-creator-only`). The creator cannot kick themselves (409 `E029-creator-not-kickable`).
- Only an `APPROVED` participation can be kicked (409 `E030-participation-not-approved`): a pending request is
  rejected instead, and a kicked player cannot be kicked again. It also works on an archived grid, like approve.
- The participation is kept with `status = KICKED`. The player cannot see the grid, check cells, see the
  participants nor join the grid room any more (`canViewGrid` is false). The dashboard shows a "Removed" badge.
- The sockets of the player (same user id, or same guest token, read from the `Requester` stored on the socket)
  receive `grid:kicked` `{ gridId }` and leave the room `grid:{gridId}` (decision 2026-12-14 #3). The room then
  receives `grid:updated`.
- Re-joining with the invitation link follows the grid's current join mode: in `OPEN` mode the participation is
  `APPROVED` again; in `APPROVAL` mode it is `PENDING` again and the creator must approve it again. The same
  participation is used (same pseudo and color). An archived grid cannot be joined.

## Real-time events summary

Join, approve, reject, kick, link and grid changes emit `grid:updated` `{ gridId }` to the grid room; deleting a grid
emits `grid:deleted` `{ gridId }` (TB-09). Kicking a player also sends `grid:kicked` `{ gridId }` to the sockets of
this player only, and removes these sockets from the room (TB-22). Sockets are authenticated with the account token or the guest token,
and only users who can view a grid can join its room. See [NOTIFICATIONCENTER.md](../../NOTIFICATIONCENTER.md).
