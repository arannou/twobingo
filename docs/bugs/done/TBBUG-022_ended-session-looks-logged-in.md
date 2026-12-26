# TBBUG-022 An ended session still looks logged in

**Status**: Fixed (2026-12-26)

## Found
Code review of 2026-12-26.

## Problem
An account has one token: a login on another device replaces it. The first device then forgets its token, but the page still
shows the username and the buttons of a logged-in user. Each action fails with "No authentication token found", or is sent
with the guest token of the browser.

Also, a player with an ended session who joins a grid is joined as a guest, but the old token is still used: the grid does not
open.

## Steps
1. Log in on a computer, then with the same account on a phone.
2. On the computer, click "Refresh" twice. Result: the username is still displayed, and the second error is not translated.

## Fix
When the account token is refused, or was removed in another tab, the page goes back to the guest state, with one message:
"Your session is not valid any more". Joining a grid with an ended session opens the grid as a guest. A normal logout shows no
message. See `setAccountListener` in `services/guestSession.js`.

Tests: `stores/__tests__/user.spec.js`, `stores/__tests__/toasts.spec.js`, `components/__tests__/Dashboard.spec.js`.
