# 18 dec 2026

## Done

| Decision | Result |
|----------|--------|
| 2026-12-14 #3: the kicked player is unsubscribed from the room | TB-22 implemented. `PUT /grids/{gridId}/participations/{participationId}/kick` (creator only). The kicked player's sockets receive `grid:kicked` and leave the room `grid:{gridId}`. See [TB-22](../features/done/TB-22_kick-player.md). |

## Decisions needed

1. **Can a kicked player join again?** On 2026-12-03 the answer was "a kicked player who tries to rejoin is refused".
   The TB-22 spec and `participation.md` say "if the grid is in `APPROVAL` mode, the kicked participant must be
   re-approved to rejoin", so re-join is now allowed and follows the current join mode:
   `APPROVAL` mode: the player goes back to `PENDING`; `OPEN` mode: the player is `APPROVED` again at once.
   Consequence: in `OPEN` mode a kick does not keep a player out; the creator must switch to `APPROVAL` mode.
   `E018-player-removed` is not sent any more. Keep this, or go back to "always refused" (one-line change in
   `ParticipationService.joinGrid`)?
   Answer: let's change this and distinct two actions. Action 1: Kicking a player is only available in Approval mode. when kicked, a player can ask to re-join.
   Action 2: Banba player forever. this action is available in Open mode and in Approval. Add a New status for a player : 'BANNED', and document the flow.

   **Applied:** kick (`PUT .../kick`) only works in `APPROVAL` mode (409 `E031-kick-needs-approval-mode` in `OPEN`
   mode); a kicked player can ask again and goes back to `PENDING`. If the grid was switched to `OPEN` mode after the
   kick, re-join follows the current mode (`APPROVED`). New ban (`PUT .../ban`, both modes, on `APPROVED`, `PENDING`
   or `KICKED`): status `BANNED`, socket event `grid:banned`, re-join always refused with 403 `E018-player-removed`.
   Flow and state table: [participation.md](../../technical/participation.md#moderation),
   spec: [TB-22](../features/done/TB-22_kick-player.md).

3. **Guest socket after account linking.** A socket opened with a guest token keeps the guest identity after the
   games are linked to an account. Kicking that player does not find this socket until it reconnects.
   Is this acceptable (rare case), or should linking also update the open sockets?
   Answer: this is acceptable, but mark this as a low priority risk for later reviews

   **Applied:** added as a Low priority item in the new "Known risks" section of
   [security.md](../../technical/security.md#known-risks) (linked from `ARCHITECTURE.md`, `participation.md` and
   `NOTIFICATIONCENTER.md`). No code change.
