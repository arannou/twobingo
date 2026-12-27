# TBBUG-025 The play page stays open after the access to the grid is lost

**Status**: Fixed (2026-12-27)

## Found
Code review of the real-time sync.

## Problem
When the grid is deleted, or the player is kicked or banned, while the socket is closed (tab hidden for 5 minutes,
network cut), `grid:deleted`, `grid:kicked` or `grid:banned` is missed. The reload on reconnection is refused, but the
play page did not show it: the player saw a dead grid.

## Steps
1. A player opens a grid, then hides the tab for more than 5 minutes.
2. The creator deletes the grid.
3. The player shows the tab again. Expected: the dashboard, with a message. Result: the grid stays open.

## Fix
- The store keeps the error of the last failed reload (`refreshError`). `GridPlayer.vue` goes back to the dashboard on
  404 (`gridPlayer.gridDeleted`), 403 and 401 (`gridPlayer.accessLost`). Network and server errors keep the grid open.
- A guest whose only grid was deleted has an unknown token: the socket is refused and `connect` never comes. On
  `connect_error` with the message `Unauthorized`, the page also reloads the grid, and leaves on 401.

Tests: `GridPlayer.spec.js`, "lost access (TBBUG-025)", and `grid.spec.js`, `refreshGrid`.
