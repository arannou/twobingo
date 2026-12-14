# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

## As

A player

## I want

to be notified when I complete a full grid with all checked cells

## So that

I know the game is over

# Functionnal details
 This is not a traditionnal bingo where we win by checking a line or column or diagonal.
 In twobingo, all users play with the same grid, and they collectivelly win by checking all cells, together. If a cell is checked by a player, it is checked for all players.
 So depending on a grid size, compute the amount of checked cells to win: 9 for a 3*3 grid...
  Broadcast the win in real time
to all participants using the existing infrastructure described in
[NOTIFICATIONCENTER.md](../../../../NOTIFICATIONCENTER.md).

# Acceptance criterias

- Frontend and backend compile, build and run without errors.
- Completing a row, column or diagonal triggers a win notification for the winning participant.
- All other connected participants are informed in real time that someone has won.
- Win detection works correctly for every supported grid size (3x3, 4x4, 5x5).
