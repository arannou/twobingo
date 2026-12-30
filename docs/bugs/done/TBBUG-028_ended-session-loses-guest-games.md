# TBBUG-028 Joining a grid with an ended session loses the older guest games

**Status**: Fixed (2026-12-30)

## Found
Known limit of pull request #26 (2026-12-26).

## Problem
A browser can have an account token and an older guest token. When the account session is ended, joining a grid sends the dead
account token: the server creates a new guest token, and the browser saves it over the old one. The old token is lost, so the
player can never open their older guest games again.

## Steps
1. Join a grid without an account, then log in with an account.
2. Log in with the same account on another device: the first session is ended.
3. On the first device, without reloading the page, join another grid. Result: the guest game of step 1 is lost.

## Fix
The join request also sends the guest token of the browser (`guestToken` in the body). The server uses it only when the
account session is ended, and only if it is a guest token. The player keeps the same token and all their guest games.

Tests: `TwobingoControllerTest` (`join_...`), `services/__tests__/api.spec.js`.
