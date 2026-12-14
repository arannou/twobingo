# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

## As

A grid creator

## I want

to choose whether cells are displayed in a fixed order or randomized per participant

## So that

I can vary the game's difficulty and fairness between players

# Functionnal details

Add a cell ordering setting on `Grid` (e.g. `cellOrder`: `FIXED` or `RANDOM`), alongside existing
customization options (see `TB-03_create-grid.md`, `TB-04_modify-grid.md`,
[database.md](../../../technical/database.md)). When `RANDOM`, each participant's view uses a stable
per-participant shuffle (the same participant always sees the same order across sessions), based on the
`Cell` list of the grid.

# Acceptance criterias

- Frontend and backend compile, build and run without errors.
- Creator can toggle the setting from the grid settings UI.
- In `RANDOM` mode, different participants can see cells in different orders; the same participant's order
  is stable across reloads.
