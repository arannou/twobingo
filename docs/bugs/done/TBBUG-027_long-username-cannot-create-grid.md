# TBBUG-027 A user with a long username cannot create a grid

**Status**: Fixed (2026-12-28)

## Found
Reading of the backend code on 2026-12-28.

## Problem
A username can have 255 characters, but the pseudo of a player only 100. The creator of a grid plays with their username
as pseudo: with a longer username, the grid was saved, then the creator could not be added. The answer was an error 500,
and each try left in the database a grid that nobody could see.

## Steps
1. Register with a username of more than 100 characters.
2. Create a grid. Result: error 500, and the dashboard is empty.

## Fix
- A pseudo that comes from the username is cut to 100 characters, also when joining a grid without a pseudo. A longer
  pseudo sent by the player is still refused.
- The grid and the participation of its creator are saved in one transaction: if one fails, nothing is saved.

The hidden grids already in the database are not repaired. They are deleted with the account of their creator.
