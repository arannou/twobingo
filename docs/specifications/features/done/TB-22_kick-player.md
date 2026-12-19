# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

## As

A grid creator

## I want

to remove a participant from my grid (kick), or to keep them out of it forever (ban)

## So that

I can moderate disruptive or unwanted players

# Functionnal details

The full flow (kick vs ban, statuses `PENDING | APPROVED | KICKED | BANNED` and their transitions) is described in
[participation.md](../../../technical/participation.md) ("Moderation" section). This spec covers the
creator-facing actions, exposed from the participants panel (see `TB-08_add-participants.md`).

Decision 2026-12-18 #1 splits the removal in two actions:
- **Kick** ("Remove"): only in `APPROVAL` join mode. The kicked player can ask to join again, and the creator
  must approve them again.
- **Ban**: in `OPEN` and `APPROVAL` join modes. The banned player can never join the grid again.

## Participants panel

- The creator sees, next to each approved participant except next to their own name (their name has a
  "(creator)" mark):
  - a "Remove" button, only when the grid is in `APPROVAL` mode;
  - a "Ban" button, in both modes.
- The creator also sees a "Ban" button next to each pending request (with "Approve" and "Reject").
- Other players never see these buttons.
- A click asks for a confirmation in the row ("Remove Ann from this grid? ... Yes / No" or
  "Ban Ann from this grid? ... Yes / No"). "Yes" kicks or bans the player.
- Errors (for example a player who was already banned) are shown above the list, translated.

## Backend: kick

`PUT /api/twobingo/grids/{gridId}/participations/{participationId}/kick`, account token of the creator.

| Case | Answer |
|------|--------|
| Creator kicks an approved participant, grid in `APPROVAL` mode | 200, the participation with `status: KICKED` |
| Grid in `OPEN` mode | 409 `E031-kick-needs-approval-mode` |
| Guest token | 401 `E002-account-required` |
| Not the creator | 403 `E014-creator-only` |
| Unknown grid | 404 `E010-grid-not-found` |
| Unknown participation, or participation of another grid | 404 `E012-participation-not-found` |
| The participation of the creator | 409 `E029-creator-not-kickable` |
| Pending participation (use reject), already kicked, or banned | 409 `E030-participation-not-approved` |
| Archived grid | Allowed, like approve and reject: moderation still works on an archived grid |

## Backend: ban

`PUT /api/twobingo/grids/{gridId}/participations/{participationId}/ban`, account token of the creator.

| Case | Answer |
|------|--------|
| Creator bans an approved, pending or kicked participant, in `OPEN` or `APPROVAL` mode | 200, the participation with `status: BANNED` |
| Guest token | 401 `E002-account-required` |
| Not the creator | 403 `E014-creator-only` |
| Unknown grid | 404 `E010-grid-not-found` |
| Unknown participation, or participation of another grid | 404 `E012-participation-not-found` |
| The participation of the creator | 409 `E029-creator-not-kickable` |
| Already banned | 409 `E032-participation-already-banned` |
| Archived grid | Allowed |

## After a kick or a ban

The participation is kept (it is not deleted) with `status = KICKED` or `BANNED`. Then:
1. The sockets of the player (same user id, or same guest token) in the grid room receive `grid:kicked` or
   `grid:banned` `{ gridId }` and leave the room (decision 2026-12-14 #3). They receive no more events of the grid.
2. The room receives `grid:updated` `{ gridId }`: the participants lists are reloaded.

The kicked or banned player:
- cannot open the grid (403 `E016-grid-not-visible`), check a cell (403 `E015-approved-participant-only`) nor see
  the participants (403), and cannot join the room again (`grid:join` is refused);
- is not in the participants lists;
- sees the grid in the dashboard with a "Removed" or "Banned" badge, without its cells and without the Play button;
- on the grid page, receives `grid:kicked` or `grid:banned`: the page goes to the dashboard with the message
  "You were removed from the grid ... by its creator." or "You were banned from the grid ... by its creator."

## Re-join

A **kicked** player can open the invitation link again. The same participation is used again (same pseudo and
color), and its status follows the current join mode:
- `APPROVAL` (the normal case): `PENDING`, the creator must approve the player again;
- `OPEN` (the creator switched the grid to `OPEN` mode after the kick): `APPROVED`, like any player in `OPEN` mode.

A **banned** player is always refused: 403 `E018-player-removed` ("You are banned from this grid"), in both modes.

An archived grid cannot be joined again (403 `E017-grid-archived`).

Note: the first version of TB-22 (2026-12-18) had only the kick, in both modes, and a kicked player could always
join again. Decision 2026-12-18 #1 added the ban and limited the kick to `APPROVAL` mode.

# Acceptance criterias

- Frontend and backend compile, build and run without errors.
- Only the grid creator can kick or ban a participant.
- A kick is only possible in `APPROVAL` mode (409 in `OPEN` mode); a ban is possible in both modes.
- The kicked or banned participant immediately loses access to the grid (no further cell updates possible).
- If the grid is in `APPROVAL` mode, the kicked participant must be re-approved to rejoin.
- A banned participant can never join the grid again.

# Tests

- Backend: `ParticipationServiceTest` (kick, kick refused in `OPEN` mode, ban in every allowed case and every
  error, re-join after a kick, banned re-join refused), `GridSyncServiceTest` (sockets removed from the room with
  `grid:kicked` or `grid:banned`), `TwobingoControllerTest` (both endpoints, error codes, access after the kick or
  ban, re-join, anonymous player, archived grid).
- Frontend: `GridParticipants.spec.js` (buttons by join mode and confirmation), `GridPlayer.spec.js`
  (`grid:kicked`, `grid:banned`), `GridCard.spec.js` (badges), `grid.spec.js` (store), `api.spec.js`
  (requests and error translation).
