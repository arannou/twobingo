# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

## As

A grid creator

## I want

to remove a participant from my grid

## So that

I can moderate disruptive or unwanted players

# Functionnal details

Deleting a `Participation` is described in [participation.md](../../../technical/participation.md)
("Moderation" section): access is revoked immediately via a real-time event, and re-joining follows the
grid's current join mode (see `TB-07_grid-join-settings.md`). This spec covers the creator-facing action,
exposed from the participants panel (see `TB-08_add-participants.md`).

## Participants panel

- The creator sees a "Remove" button next to each approved participant, except next to their own name
  (their name has a "(creator)" mark). Other players never see this button.
- A click asks for a confirmation in the row ("Remove Ann from this grid? ... Yes / No"). "Yes" kicks the player.
- Errors (for example a player who was already removed) are shown above the list, translated.

## Backend

`PUT /api/twobingo/grids/{gridId}/participations/{participationId}/kick`, account token of the creator.

| Case | Answer |
|------|--------|
| Creator kicks an approved participant | 200, the participation with `status: KICKED` |
| Guest token | 401 `E002-account-required` |
| Not the creator | 403 `E014-creator-only` |
| Unknown grid | 404 `E010-grid-not-found` |
| Unknown participation, or participation of another grid | 404 `E012-participation-not-found` |
| The participation of the creator | 409 `E029-creator-not-kickable` |
| Pending participation (use reject) or already kicked | 409 `E030-participation-not-approved` |
| Archived grid | Allowed, like approve and reject: moderation still works on an archived grid |

The participation is kept with `status = KICKED` (it is not deleted). Then:
1. The sockets of the kicked player (same user id, or same guest token) in the grid room receive
   `grid:kicked` `{ gridId }` and leave the room (decision 2026-12-14 #3). They receive no more events of the grid.
2. The room receives `grid:updated` `{ gridId }`: the participants lists are reloaded.

The kicked player:
- cannot open the grid (403 `E016-grid-not-visible`), check a cell (403 `E015-approved-participant-only`) nor see
  the participants (403), and cannot join the room again (`grid:join` is refused);
- sees the grid in the dashboard with a "Removed" badge and without its cells;
- on the grid page, receives `grid:kicked`: the page goes to the dashboard with the message
  "You were removed from the grid ... by its creator."

## Re-join

A kicked player can open the invitation link again. The same participation is used again (same pseudo and color),
and its status follows the current join mode:
- `OPEN`: `APPROVED`, the player plays again at once;
- `APPROVAL`: `PENDING`, the creator must approve the player again.

An archived grid cannot be joined again (403 `E017-grid-archived`).

Note: this replaces the choice of 2026-12-03 "a kicked player who tries to rejoin is refused"
(`E018-player-removed` is not sent any more). To keep a player out, the creator sets the grid to `APPROVAL` mode.

# Acceptance criterias

- Frontend and backend compile, build and run without errors.
- Only the grid creator can kick a participant.
- The kicked participant immediately loses access to the grid (no further cell updates possible).
- If the grid is in `APPROVAL` mode, the kicked participant must be re-approved to rejoin.

# Tests

- Backend: `ParticipationServiceTest` (kick, re-join), `GridSyncServiceTest` (sockets removed from the room),
  `TwobingoControllerTest` (endpoint, error codes, access after the kick, re-join, anonymous player, archived grid).
- Frontend: `GridParticipants.spec.js` (button and confirmation), `GridPlayer.spec.js` (`grid:kicked`),
  `grid.spec.js` (store), `api.spec.js` (request and error translation).
