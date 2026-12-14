# TBBUG-009 GET /grids/{gridId}/users returns full user entities

**Status**: Fixed (2026-12-14) (found by reading the code, not reproduced)

## Found
2026-12-14, while adding the access checks of TB-10.

## Problem
`GET /api/twobingo/grids/{gridId}/users` returns the `User` JPA entities as JSON. The `User` class has the
`password` hash, the `connectionToken` and the `participations` list, and Gson serializes all fields.
Any user with a valid token can call it for any grid. The frontend does not use this endpoint.

## Steps
1. With any valid token, `GET /api/twobingo/grids/1/users`.
2. Expected: no password hash or token in the answer (or no endpoint at all).

## Proposed fix
Remove the endpoint (the participants list `GET /grids/{gridId}/participations` replaces it), or return a DTO
with the username only, for participants of the grid.

## Fix
The endpoint `GET /grids/{gridId}/users` is removed from `TwobingoController`, with
`ParticipationService.getUsersByGrid` (nothing else used it) and its unit test. The frontend did not use it.
The participants list is still available with `GET /grids/{gridId}/participations`.
Test: `TwobingoControllerTest.gridUsersEndpoint_isRemoved` (the answer is not 200 and has no password nor token).
