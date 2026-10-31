# Participation & Join Workflow

This document centralizes how users (registered or not) join and participate in a grid game.
It is referenced by all feature specs dealing with participants, join settings or moderation,
to avoid repeating this logic in each spec.

## Entity

See `Participation` entity in [database.md](./database.md). Key fields reused below:
- `grid` — the joined grid
- `user` — nullable reference to a registered `User` (null for anonymous/unregistered players)
- `pseudo` — display name, always required (even for registered users, it can differ from `username`)
- `color` — participant color on the grid
- `status` — PENDING | APPROVED | KICKED = whether the creator approved this participation

## Join modes

A grid has a `joinMode`, configured by its creator (see `TB-07_grid-join-settings.md`):
- **OPEN (link)**: anyone with the grid link can join immediately, `status` is set to `APPROVED` automatically.
- **APPROVAL**: joining creates a `Participation` with `status = PENDING`. The player cannot see/check cells
  until the creator approves the request. The creator can see list of pending requests in the Participant tab of their grid dashboard.

## Joining protocol

Joining a grid needs a link, in any `joinMode`. The link has format http://<baseURL>/join/<shareURL>
Navigating to this link displays a page where the invited user can either login, create an account or join anonymously with just a pseudo. In any case, the shareURL is kept in memory to continue the invitation.
Then, if the `joinMode` is open, the participation is directly approved and invited user is redirected to the grid player.
If the `joinMode` is by approval, the screen displays the status of participation = PENDING. Once the Participation is approved, the user need to refresh its browser and will be redirected to the grid player.

## Anonymous / unregistered users

Per [specifications.md](../specifications/specifications.md), joining a game only requires a `pseudo`,
no account is needed. In that case `Participation.user` is `null`. Anonymous participants:
- Can play (check/un-check cells) like registered participants, once approved if required.
- Cannot create or own a grid.
- If they later create an account with a matching username, past anonymous participations are not
  automatically linked (out of scope, see `Future Enhancements` in [ROADMAP.md](../specifications/ROADMAP.md)).

## Moderation

The grid creator can remove a `Participation` at any time (see `TB-22_kick-player.md`). Removal:
- Revokes access to the grid for that participant (`status` = kicked) and can no longer play or see the grid
- If the grid is in `APPROVAL` mode, the removed participant must request to join again and be re-approved.

## Real-time events summary

OUT OF scope for now
All join/approve/kick actions must be broadcast through the existing Socket.io NotificationCenter
infrastructure described in [NOTIFICATIONCENTER.md](../../NOTIFICATIONCENTER.md). Do not introduce a
parallel real-time mechanism.
