# Description

**Priority**: High (see [ROADMAP.md](../../ROADMAP.md))

## As

A user

## I want

a nice an funny UI

## So that

i can enjoy the game

# Functionnal details

get inspiration from https://skribbl.io/, https://garticphone.com/fr

# Acceptance criterias

- a design chart is redacted with chosen typo, rules, colors
- the UI is nice and playable on a smartphone
- UX choices are documented
- the UI is modern, playful joyful fresh but not to complicated

# Implementation

- The design chart is [design-chart.md](../../../technical/design-chart.md): colours with their contrast, typography,
  shapes, components, motion, phone rules, and the UX choices with their reasons.
- **Look**: purple page with bingo dots, content on paper panels, buttons like the keys of a toy, a title font
  (Fredoka) and a text font (Nunito). Light and dark themes. The colours are variables in `style.scss`.
- **Game**: a checked cell gets an ink stamp and a tick. The themes and the colours saved with the grids still work.
  When the grid is completed, the message is big and some confetti fall once.
- **Phone**: one compact header line, the grid uses the whole width, the 4x4 and 5x5 cells are taller than wide,
  the players are below the grid, everything to touch is at least 44 px.
- The fonts are files of the site. The browser sends no request to another server.
- The behaviour did not change. The only new code in a script is the size of the text of a cell (`CellComponent.vue`).

Checked in Chromium with a simulated API, on 33 page states, in both themes, at 1280x800, 390x844 and 360x740:
axe finds no problem (contrast included), and no page scrolls sideways.

## Not covered yet

- Test on a real phone, and in Firefox and Safari.
- The names of the themes and colours of the grids ("square", "Black and white") are only in English.
- A very long text in a 5x5 grid makes its row taller, so the whole grid can need scrolling on a phone.
- The profile and settings pages do not exist yet (disabled entries of the menu).
- The number TB-25 is used by two specifications: this one and
  [TB-25_production-settings-and-dependencies.md](../backlog/TB-25_production-settings-and-dependencies.md).
