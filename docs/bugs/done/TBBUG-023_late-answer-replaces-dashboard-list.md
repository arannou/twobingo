# TBBUG-023 A late answer replaces the list of the dashboard

**Status**: Fixed (2026-12-26)

## Found
Code review of 2026-12-26.

## Problem
The last answer received wins, also when it is not the answer of the last request. The dashboard can show the archived grids in
the list of active grids, or the grids of the previous user after a logout.

## Steps
1. With a slow network, check and uncheck "archived" quickly.
2. If the first answer arrives last, the archived grids are displayed while the box is not checked.

## Fix
`fetchForUser` in `stores/grid.js` only uses the answer of the latest request. A login or a logout clears the list and ignores the
running requests.

Tests: `stores/__tests__/grid.spec.js`.
