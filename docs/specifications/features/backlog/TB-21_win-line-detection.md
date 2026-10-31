# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

## As

A player

## I want

to be notified when I complete a full row, column or diagonal of checked cells

## So that

I know I've won the game, like in a traditional bingo

# Functionnal details

Compute the win condition from the checked `Cell`s of a grid (see
[database.md](../../../technical/database.md)), based on the grid's size (3x3, 4x4 or 5x5, see
`TB-03_create-grid.md`). A win is any fully checked row, column or diagonal. Broadcast the win in real time
to all participants using the existing infrastructure described in
[NOTIFICATIONCENTER.md](../../../../NOTIFICATIONCENTER.md).

# Acceptance criterias

- Frontend and backend compile, build and run without errors.
- Completing a row, column or diagonal triggers a win notification for the winning participant.
- All other connected participants are informed in real time that someone has won.
- Win detection works correctly for every supported grid size (3x3, 4x4, 5x5).
