# Description

**Priority**: High (see [ROADMAP.md](../../ROADMAP.md))

## As

A player

## I want

the grid I'm viewing to update live when other participants check/un-check cells

## So that

I don't need to manually refresh the page to see the game's progress

# Functional details

Use the existing Socket.io real-time infrastructure fully described in
[NOTIFICATIONCENTER.md](../../../../NOTIFICATIONCENTER.md) (backend `NotificationCenter` service, frontend
`notificationCenter.js` service and `notifications` store). Do not introduce a parallel real-time mechanism.
Relevant events: `grid:updated`, `cell:changed` (already listed as examples in that document).

# Acceptance criterias

- Frontend and backend compile, build and run without errors.
- Checking/un-checking a cell is reflected on all other connected clients within a few seconds, without
  a manual page refresh.
- Reconnection after a temporary disconnect resyncs the grid state (see automatic reconnection settings in
  [NOTIFICATIONCENTER.md](../../../../NOTIFICATIONCENTER.md)).
