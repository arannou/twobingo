# TBBUG-011 Creating the account and linking the guest games are not one transaction

**Status**: Fixed (2026-12-17)

## Found
Review of 2026-12-14 ([review-2026-12-14_agentic-specs.md](../../reviews/review-2026-12-14_agentic-specs.md),
finding P3-3).

## Problem
`TwobingoController.createUser` called `userService.createUser`, then `participationService.linkGuestParticipations`,
without a transaction. If the linking failed (database error), the answer was an error, but the account was
already saved. When the user tried again, they got "username already exists".

## Steps
1. A guest plays anonymously, then registers with `guestToken` and `pseudo`.
2. The database fails while the guest games are linked.
3. Result: error, but the account exists. Expected: error, and no account.

## Fix
- New method `UserService.registerUser(user, guestToken, pseudo)`, `@Transactional`: it creates the account and
  links the guest games. If one step fails, nothing is saved. The controller calls it.
- `GridSyncService` sends its socket events after the commit when a transaction is active, and sends nothing if
  the transaction is rolled back. Without a transaction (all other endpoints), events are sent at once, as before.

Tests: `RegistrationTransactionTest.registerUser_whenLinkingFails_doesNotCreateTheAccount` (H2, real transaction),
`UserServiceTest.registerUser_*`, `GridSyncServiceTest.notifyGridUpdated_insideTransaction_waitsForCommit`,
`GridSyncServiceTest.notifyGridUpdated_insideRolledBackTransaction_sendsNothing`.
