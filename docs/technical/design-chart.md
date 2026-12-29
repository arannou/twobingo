# Design chart

The look of the Twobingo site (TB-28). The idea: a party game on a table. The page is purple, with bingo balls.
The content is on sheets of paper. The buttons are the keys of a toy. The players stamp the cells with ink.

The inspiration is skribbl.io and garticphone.com: strong colours, round shapes, few elements. Nothing is copied from them.

## Rules

1. One main action for each screen: the yellow button.
2. The text is on a panel, not directly on the page. Only the header and the footer are on the page.
3. The text contrast is at least 4.5:1, in both themes. The border of a field is at least 3:1.
4. A colour never gives an information alone: there is also a text or a sign.
5. Everything can be used with a keyboard, with a visible focus.
6. No colour or font directly in a component: use the variables of `frontend/src/style.scss`.
7. All the motion stops when the user asks for less motion.

## Colours

The theme follows the system (`prefers-color-scheme`). The contrast is the one of the WCAG.

| Use | Variables | Light | Dark | Contrast (light / dark) |
|---|---|---|---|---|
| Page, from top to bottom | `--page`, `--page-end` | `#5b45c9` to `#7d3fae` | `#1a1533` to `#2e1a45` | white text on a dot: 5.3 / 13.1 |
| Panel | `--paper` | `#fffdf7` | `#282342` | |
| Text on a panel | `--text` | `#4a4263` | `#d9d4ea` | 9.2 / 10.3 |
| Titles and names | `--text-h` | `#221a40` | `#f6f3ff` | 16.0 / 13.6 |
| Links | `--link` | `#4b32c3` | `#c9bcff` | 8.1 / 8.6 |
| Block inside a panel | `--paper-soft` | `#f3effc` | `#353056` | text: 8.3 / 8.5 |
| Field, with its border | `--field`, `--border` | `#ffffff`, `#857ba8` | `#1c1833`, `#8d83b3` | border on the panel: 3.8 / 4.3 |
| Primary button | `--primary` | `#ffce3a` | same | dark text: 10.2 |
| Secondary button | `--secondary` | `#e4dcff` | `#4a3f82` | 9.3 / 8.0 |
| Danger button, error | `--danger`, `--failure` | `#c62f3f` | same | white text: 5.4 |
| Success | `--success` | `#1f7a45` | same | white text: 5.4 |
| Information | `--info` | `#bfe0ff` | same | dark text: 11.9 |
| Loading, badges, victory | `--warning` | `#ffce3a` | same | dark text: 11.0 |

`--ball-1` (yellow), `--ball-2` (pink) and `--ball-3` (turquoise) are only for decoration.

### Grids

The colour of a grid is saved in the database (`frontend/src/variables.js`). It is the same in both themes. Each colour
has its own ink, chosen to be clearly different from the cell. The text of a cell is always black.

| Grid colour | Cell | Ink | Text on the cell | Text on the ink |
|---|---|---|---|---|
| Black and white | `#ffffff` | pink `#ff7ab5` | 21.0 | 8.7 |
| Green | `#aaffaa` | violet `#b58cff` | 17.6 | 8.2 |
| Blue | `#aaaaff` | yellow `#ffd23f` | 9.9 | 14.5 |

## Typography

| Font | Weight | Use |
|---|---|---|
| Fredoka (`--title-font`) | 600 | titles, buttons, menu |
| Nunito (`--body-font`) | 400 and 700 | text, fields, cells |

- The two fonts have the SIL Open Font License 1.1. They come from the `@fontsource` packages, and `main.js` imports
  only these weights, for the Latin alphabets.
- The fonts are files of the site. There is no request to Google Fonts, so no personal data (IP address) is sent to
  another company. A `Content-Security-Policy` with `font-src 'self'` works. No such policy is set today.
- The base size is 18 px, and 16 px under 1024 px. The fields are never under 16 px: an iPhone zooms on smaller fields.

## Shapes and spacing

- Round corners: 1.25rem for a panel (`--radius`), 0.75rem for a button, a field or a cell (`--radius-small`).
- Solid lower edge, without blur: 6 px for a panel, 4 px for a button, 3 px for a cell.
- Space inside a panel: 1.5rem, and 1rem on a phone. Space between two panels: 1.25rem.
- Size to touch: at least 44 px (`--touch`). The small buttons are 36 px high only with a mouse on a wide screen.

## Components

| Component | How to use it |
|---|---|
| Panel | class `panel`; add `panel-narrow` for a page with one form |
| Button | `<button>` is secondary. `primary`: the main action. `danger`: the last click before something is lost. `small`: in a list |
| Banner | `banner` with `error-message`, `info-message` or `loading-message` |
| Three balls | class `balls`, for an empty or a simple page |
| Cell | `CellComponent.vue`; the theme and the colour are classes on the grid around it |

To change the colours of a button, set `--button`, `--button-text` and `--button-edge`.

### Checked cell

- A round ink stamp appears behind the text. The stamps are turned a little, so they look made by hand.
- A dark tick appears in the corner. It gives the state without the colour.
- The real checkbox is still there, transparent, on the whole cell: the keyboard and the screen readers use it.

### Themes of a grid

- `square`: cells with round corners.
- `round`: circles. A cell that is taller than wide has the shape of a pill.

## Motion

| Motion | Duration |
|---|---|
| A button or a cell goes down when it is pressed | 0.08 s |
| The stamp hits the cell | 0.3 s |
| A toast comes in | 0.25 s |
| The victory message pops, the confetti fall once | 0.6 s, less than 4 s |

With `prefers-reduced-motion`, there is no animation, no transition and no confetti. The confetti are drawn with CSS.
They do not block the clicks and are hidden from the screen readers.

## Phone

- The site is made for a width of 360 px or more, and still works at 320 px. No page scrolls sideways.
- The header is one line. The user name is in the menu, because there is no room for it.
- The grid uses the whole width. At 360 px, a cell is about 107 px wide in 3x3, 78 px in 4x4 and 61 px in 5x5.
- The cells are taller than wide: 1.2 times in 4x4, 1.35 times in 5x5.
- Under 1024 px, the players are below the grid.

| Limit | Variable | Change |
|---|---|---|
| 1024 px | `$breakPointBig` | one column |
| 640 px | `$breakPointMedium` | phone: compact header, taller cells, small buttons of 44 px |
| 350 px | `$breakPointSmall` | no decoration in the header |

## UX choices

| Choice | Reason |
|---|---|
| Yellow for the main action | It is the opposite of purple: the eye finds it at once, in both themes. Green and red would look like "yes" and "no". |
| Red only for the last confirmation | If all the "delete" and "ban" buttons are red, nobody sees the real danger. |
| The whole cell is the button | During a match or a trip, the player looks somewhere else. A big target is easier to touch. |
| The tick is outside the text, in the corner | The old checkbox hid the text of the small cells. |
| Tall cells on a phone | A phone has free height, not free width. More words fit and the target is bigger. |
| The text of a cell gets smaller when it is long | Short words are easy to read from far away. The minimum is 11 px on a phone and 13 px on other screens. |
| A very long text makes its row taller | A cut text would hide a part of the game, and a phone has no tooltip. |
| In the editor on a phone, the field of a cell takes the whole row | It is not possible to write in a field of 61 px. |
| On a wide screen, the grid is limited by the height of the window | The player sees the whole grid without scrolling (if there is no message above it). |
| The names of the players are after the grid on a phone | The grid is the game. The list is only looked at sometimes. |
| The confetti fall once, for a few seconds | It is a party, but the players still want to read the grid. |
| Login: title first, link to the other form at the end | The user knows where they are, and the first field is reached at once with the keyboard. |

## Before a change

1. Check the contrast of the new pair of colours, in both themes, and update this page.
2. Look at the page at 360 px and 1280 px, in light and dark, with long French words.
3. Try with the keyboard and with less motion.
