# Description

**Priority**: High (see [ROADMAP.md](../../ROADMAP.md))

## As

A grid creator

## I want

to choose how other players can join my grid: either freely via a shared link, or subject to my approval

## So that

I control who participates in my game

# Functional details

Introduce a join mode setting on `Grid` (e.g. `joinMode`: `OPEN` or `APPROVAL`), configurable from the grid
settings UI, alongside existing customization options (see `TB-04_modify-grid.md`). The approval workflow
itself (pending participants, notifications, real-time updates) is fully described in
[participation.md](../../../technical/participation.md); this spec only covers the setting itself.

# Technical details

Add to Grid Model a property `shareURL` — random UUID used for invitations.
Change Participation Model: `isApproved` (boolean) is replaced by `status`

# Acceptance criterias

- Frontend and backend compile, build and run without errors.
- Creator can switch a grid between `OPEN` and `APPROVAL` join modes from the grid settings.
- New join requests follow the currently selected mode (see [participation.md](../../../technical/participation.md)).
- Only the grid creator can change this setting.
- If creator changes the grid to `OPEN`, pending participations are automatically approved

# OUT of scope

- participation tab in creator's grid dashboard (in TB-08)
- real time updates in both creator and participant sides (TB-09)
