# TBBUG-015 The avatar is broken on the play page and in the production build

**Status**: Fixed (2026-12-23)

## Found
Screenshots of the accessibility audit of 2026-12-23 (TB-11).

## Problem
`UserThumbnail.vue` used the relative path `src/assets/avatars/<name>`. On a nested route, the browser looked for
`/play/src/assets/...`. In the production build, the avatars were not in `dist/` at all.

## Steps
1. Log in and open a grid (`/play/1`).
2. Result: a broken image in the header. Expected: the avatar.

## Fix
The avatar URLs come from the bundler (`import.meta.glob`), so the files are part of the build. An unknown avatar
name shows the placeholder.

Tests: `frontend/src/components/UserComponents/__tests__/UserThumbnail.spec.js`.
