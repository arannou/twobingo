# Description

**Priority**: Medium (see [ROADMAP.md](../../ROADMAP.md))

## As

A user without a Twobingo account

## I want

to join a grid with only a pseudo, then create an account and link it to my pseudo

## So that

I can play without an account, and find my previous games once I have one

# Functionnal details

Answers of the daily meeting: [decisions-2026-12-03.md](../../decisions/decisions-2026-12-03.md) (22:40).
Join workflow: [participation.md](../../../technical/participation.md).

## Pseudo and username

- A pseudo is the name of a player **in one grid**. A username is the name of an account. They are distinct:
  user "TOTO" can join a grid as "TITI" and another grid as "TATA".
- When joining, the suggested pseudo is the username (or, for an anonymous player, the last pseudo used in
  this browser). The player can change it.
- A pseudo is unique in a grid (case is ignored). If it is already used, an error is shown and the player
  must pick another one.

## Anonymous join

- The invitation page (`/join/<shareURL>`) lets a player without an account join with a pseudo only
  ("Join without an account"). Login and register stay available on the same page.
- The participation has no user (`Participation.user = null`). The backend creates a **guest token** and
  returns it once; the browser keeps it (localStorage). The same browser reuses it for its next anonymous games.
- The guest token works like a connection token for the player's own games only: open the grid, check cells,
  see the participants, list the grids on the dashboard, receive real-time events. It cannot create, edit,
  archive or delete grids.
- Join mode and status rules are the same as for registered users (OPEN: approved, APPROVAL: pending).
- Once joined, the grid stays available: the dashboard of this browser lists it, until the player is kicked.

## Link to an account

- On the register page, if the browser has a guest token, the player can tick "Link the games I played
  without an account, with this pseudo" (ticked by default, the pseudo is pre-filled with the last pseudo).
- At registration, the anonymous participations **of this browser** that use this pseudo get the new account
  as user. Other anonymous games of the browser stay anonymous.
- If the account already participates in a grid (should not happen for a new account), that game is not linked.

# Acceptance criterias

- Frontend and backend compile, build and run without errors.
- A player without an account can join a grid with a pseudo, play it, and find it again on the dashboard
  after closing and reopening the browser.
- Joining with a pseudo already used in the grid shows an error, and the player can pick another pseudo.
- After creating an account with "link my games" ticked, the games played anonymously with that pseudo are
  in the account's dashboard, also on another device.

# Implementation

See [participation.md](../../../technical/participation.md#anonymous--unregistered-users-tb-10).
