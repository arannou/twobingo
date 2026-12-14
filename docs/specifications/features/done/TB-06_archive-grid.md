# Description

**Priority**: High (see [ROADMAP.md](../../ROADMAP.md))

## As

A grid creator

## I want

to archive a grid I no longer actively use, without deleting it

## So that

I keep its history and content without cluttering my active grids list

# Functionnal details

The `Grid.isArchived` field already exists (see [database.md](../../../technical/database.md)). Archived
grids are hidden from the default dashboard list but remain accessible through a dedicated "archived" view.
Archiving is reversible (the creator can unarchive). Archiving a grid does not delete its cells or
participations, and does not affect existing participants' ability to view it in read-only mode.

# Acceptance criterias

- Frontend and backend compile, build and run without errors.
- Archiving/unarchiving a grid updates `isArchived` and is reflected immediately in the UI.
- Archived grids are excluded from the main (non-archived) dashboard list.
- Only the grid creator can archive/unarchive their own grid.
