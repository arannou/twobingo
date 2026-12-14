# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

## As

A user

## I want

to see toast popups confirming my actions or reporting errors

## So that

I get immediate, non-intrusive feedback about what happened

# Functionnal details

Reuse the existing `NotificationDisplay` component and `notifications` Pinia store, both described in
[NOTIFICATIONCENTER.md](../../../../NOTIFICATIONCENTER.md). This spec extends their usage beyond socket
events to also cover local frontend actions: API call success (grid created/updated/deleted, see
`TB-03_create-grid.md` and `TB-04_modify-grid.md`) and API call errors.

# Acceptance criterias

- Frontend compiles, builds and runs without errors.
- A success toast is shown after creating, updating, deleting or archiving a grid.
- An error toast is shown when an API call fails, with a user-understandable message.
- Toasts auto-dismiss after a few seconds (reusing existing behavior) and can be manually dismissed.
