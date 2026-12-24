# TBBUG-017 The "owner only" filter of the dashboard does nothing

**Status**: Fixed (2026-12-24)

## Found
Code review of 2026-12-23, while adding the axe tests.

## Problem
`Dashboard.vue` uses `gridStore.filterOwner` and `gridStore.toggleOwnerFilter`, which do not exist in `stores/grid.js`.
The checkbox changes nothing. It should show only the grids created by the user.

## Steps
1. Log in with an account that created a grid and joined the grid of another user.
2. Check the "owner only" box of the dashboard. Result: both grids are still displayed.

## Fix
`stores/grid.js` has a `filterOwner` state, and `Dashboard.vue` shows only the grids whose `creatorUsername` is the
logged-in user. The filter does nothing without an account: the checkbox is hidden, so it must not hide the games of a guest.

Tests: `components/__tests__/Dashboard.spec.js`.
