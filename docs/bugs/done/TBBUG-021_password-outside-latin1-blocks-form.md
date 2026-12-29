# TBBUG-021 A password with "€" or "œ" blocks the login page

**Status**: Fixed (2026-12-25)

## Found
Daily code review.

## Problem
`btoa` refuses the characters outside of Latin-1 (`€`, `œ`, emoji). The error was not caught: no message, and the form
stayed in the loading state.

## Steps
1. Open `/register` and choose the password `mot€passe-1`.
2. Result: nothing happens. The account should be created.

## Fix
- `services/passwordEncoding.js`: such a password is sent as the Base64 of its UTF-8 bytes. The other passwords are sent as
  before, so the existing accounts still work.
- `UserService.typedPassword` reads both forms, so the password rules count the characters and not the bytes.

The admin password (`TWOBINGO_ADMIN_PASSWORD`) still only accepts Latin-1 characters.

Tests: `user.spec.js`, `UserServiceTest.createUser_withShortUtf8Password_isRejected`.
