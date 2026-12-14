# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

## As

A user relying on assistive technologies (screen readers, keyboard navigation)

## I want

all interactive elements to have proper aria labels, titles and semantic markup

## So that

I can use Twobingo regardless of my abilities

# Functionnal details

Apply the accessibility guidelines described in
`agents/instructions/a11y.instructions.md` across all existing and future components: grid creation/edition
forms, grid cells, participants panel, navigation, dialogs/popups (e.g. the delete confirmation from
`TB-04_modify-grid.md`). This spec does not redefine those rules, it only tracks their application to the
current UI.

# Acceptance criterias

- Frontend compiles, builds and runs without errors.
- Automated accessibility audit (e.g. axe/Lighthouse) reports no critical/serious violations on main pages
  (dashboard, grid creation, grid play view).
- All interactive elements are reachable and operable via keyboard only.
