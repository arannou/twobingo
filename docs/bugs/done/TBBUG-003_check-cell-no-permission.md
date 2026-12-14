# TBBUG-003 PUT /cells/{cellId}: no participant check, unknown cell is 500

**Status**: Fixed (2026-12-14)

## Found
Review of TB-09 / TB-13 (decision log 2026-12-03 22:48).

## Problem
- Any user with a valid token could check or un-check a cell of any grid, even without participating.
- An unknown cell id threw a `RuntimeException` that was not caught: **500 Internal Server Error**.

## Steps
1. User A creates a grid. User B, who did not join it, sends `PUT /api/twobingo/cells/{cellId}` `{"checked":true}`.
2. Result: 200. Expected: 403.
3. `PUT /api/twobingo/cells/999999`. Result: 500. Expected: 404.

## Fix
`GridService.checkCell` takes the requester: only **approved** participants (registered or anonymous) can
check cells (403 otherwise). An unknown cell throws `NoSuchElementException`, answered 404.
Tests: `GridServiceTest.checkCell_byNonApprovedParticipant_isForbidden`, `GridServiceTest.checkCell_unknownCell_throws`,
`TwobingoControllerTest.checkCell_byNonParticipantOrUnknownCell_isRefused`.
