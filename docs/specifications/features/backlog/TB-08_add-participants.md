# Description

**Priority**: High (see [ROADMAP.md](../../ROADMAP.md))

## As

A grid creator or player

## I want

to see the list of participants of a grid, and approve or reject pending join requests

## So that

I know who is playing and can moderate access to my grid

# Functionnal details

Display a participants panel listing each `Participation`'s pseudo and color (see
[database.md](../../../technical/database.md)). When the grid's join mode is `APPROVAL` (see
`TB-07_grid-join-settings.md`), pending participants are shown separately and the creator can approve or
reject them. The underlying join/approval workflow and real-time behavior are described in
[participation.md](../../../technical/participation.md); this spec covers the UI/listing only.

# Acceptance criterias

- Frontend and backend compile, build and run without errors.
- Participants list shows all approved participants with pseudo and color.
- In `APPROVAL` mode, pending participants are visible to the creator with approve/reject actions.
- List updates live for all connected users (see [participation.md](../../../technical/participation.md)
  real-time events section).
