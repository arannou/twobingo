# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

## As

A user

## I want

to see toast popups confirming my actions or reporting errors

## So that

I get immediate, non-intrusive feedback about what happened

# Functionnal details

Reuse the existing `NotificationDisplay` component and `notifications` Pinia store, both described in
[NOTIFICATIONCENTER.md](../../../../NOTIFICATIONCENTER.md). This spec extends their usage beyond socket
events to also cover local frontend actions: API call success (grid created/updated/deleted, see
`TB-03_create-grid.md` and `TB-04_modify-grid.md`) and API call errors.

# Acceptance criterias

- Frontend compiles, builds and runs without errors.
- A success toast is shown after creating, updating, deleting or archiving a grid.
- An error toast is shown when an API call fails, with a user-understandable message.
- Toasts auto-dismiss after a few seconds (reusing existing behavior) and can be manually dismissed.

# Implementation

- The `NotificationDisplay` component did not exist yet (the old `NOTIFICATIONCENTER_UPDATED.md` only described
  it). It is created in `frontend/src/components/NotificationDisplay.vue` and mounted once in `App.vue`.
  It uses a new Pinia store `frontend/src/stores/toasts.js` (`useToastStore`). The socket store
  `notifications.js` is not changed.
- Toasts close by themselves after 4 seconds (`TOAST_DURATION`) and have a close button.
- Success toasts: grid created, saved, deleted, archived, unarchived (`toast.*` keys in `en-US.json` and `fr-FR.json`).
- Error toasts: the API errors of these actions. The text is the translated error code (see
  [error-codes.md](../../../technical/error-codes.md)). Before, a failed grid creation showed nothing at all.
- The inline error banners of `GridCard.vue` (archive, delete) are replaced by toasts. The validation errors of
  `GridEditor.vue` stay in the form.
- The validation errors and the labels of `GridEditor.vue` are translated (`gridEditor.*` keys); the error is kept
  as a locale key, so it changes with the language.
- Technical documentation: [ARCHITECTURE.md](../../../technical/ARCHITECTURE.md#toast-notifications-tb-12).
- Tests: `stores/__tests__/toasts.spec.js`, `components/__tests__/NotificationDisplay.spec.js`,
  `GridCard.spec.js` (toasts section), `GridEditor.spec.js`.

## Not covered yet

- Other screens (join, participants moderation, login) still show their errors inline. They can use
  `useToastStore` later in the same way.
