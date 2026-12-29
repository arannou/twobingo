# TBBUG-019 "Create" can overwrite the last played grid

**Status**: Fixed (2026-12-25)

## Found
Daily code review.

## Problem
The play page leaves its grid in the store (`selectedGrid`). The editor opened any selected grid in edit mode, also on the
page to create a grid. Saving then replaced the played grid instead of creating a new one.

## Steps
1. Create a grid and play it.
2. Go back to the dashboard with the title of the site, and click on "Create".
3. Result: the form shows the played grid. It should be empty.

## Fix
`GridEditor.vue`: the route decides. `/grid-creator` is always an empty form; `/grid-editor?gridId=` only edits this grid.

Tests: `GridEditor.spec.js`.
