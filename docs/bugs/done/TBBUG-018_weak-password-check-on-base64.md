# TBBUG-018 Weak passwords are accepted at registration

**Status**: Fixed (2026-12-25)

## Found
Implementation of the admin account (TB-16).

## Problem
The frontend sends the password in Base64 (`stores/user.js`). `UserService.checkNewPassword` checked this text, not the
password typed by the user: `password` was `cGFzc3dvcmQ=`, which is long enough and not in the list of common passwords.
The rules of TB-19 (8 characters, not a common password, not the username) did nothing on the site.

## Steps
1. Open `/register` and choose the password `password`, or `secret`.
2. Result: the account is created. It should be refused with `E035-password-too-weak`.

## Fix
`checkNewPassword` also checks the decoded password. The saved hash is still the one of the Base64 text, so the existing
accounts, also with a weak password, still work.

The BCrypt limit of 72 bytes is for the Base64 text: 54 characters for the user.

Tests: `UserServiceTest.createUser_withWeakPasswordSentInBase64_isRejected`.
