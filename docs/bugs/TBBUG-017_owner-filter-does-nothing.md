# TBBUG-017 The "owner only" filter of the dashboard does nothing

**Status**: Open

## Found
Code review of 2026-12-23, while adding the axe tests.

## Problem
`Dashboard.vue` uses `gridStore.filterOwner` and `gridStore.toggleOwnerFilter`, which do not exist in `stores/grid.js`.
The checkbox changes nothing. It should show only the grids created by the user.

## Steps
1. Log in with an account that created a grid and joined the grid of another user.
2. Check the "owner only" box of the dashboard. Result: both grids are still displayed.
