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

# Implementation

The file `agents/instructions/a11y.instructions.md` does not exist in the repository. WCAG 2.1 AA is used instead.

- **Cells**: when playing, each cell is a real checkbox and its label covers the cell. One action sends one request.
  In the editor, each cell is a button that opens the text field. Enter or leaving the field keeps
  the text, Escape restores the previous one (decision 2026-12-23).
- **Header**: the title is a link, the language list has a name, `<html lang>` follows the language. The user menu
  closes with Escape. "Profile" and "Settings" have no page yet: they are disabled.
- **Login and register**: real form with visible labels. A second Enter during the request is ignored.
- **Confirmations** (delete, remove, ban): the focus goes to "No", Escape cancels.
- **Messages**: errors use `role="alert"`, information uses `role="status"`.
- **Colours**: the text contrast is at least 4.5:1 in both themes (variables in `style.scss`). The checked cells are
  darker instead of transparent.

Result of axe on 16 page states in both themes, with a simulated API: 78 critical or serious findings before, 0 after.

## Not covered yet

- Test with a real screen reader, and in Firefox and Safari.
- The names of the themes and colours, and some errors of `stores/user.js`, are only in English.
- The axe audit of the tests (`frontend/src/__tests__/accessibility.spec.js`, decision 2026-12-23) runs in jsdom: it does
  not check the colour contrast, which needs a real browser.
