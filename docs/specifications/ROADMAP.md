# Backlog

## Done

* TB-01_basic-backend-api.md : create backend and basic api
* TB-02_basic-frontend-ui.md : create frontend and basic ui
* TB-03_create-grid.md : Add feature to create grid
* TB-04_modify-grid.md : Add feature to edit and delete grids
* TB-22_kick-player.md : feature: kick a player
* TB-14_password-encryption.md : passwords hashed with BCrypt, old plain text passwords migrated
* TB-15_user-last-login.md : user last login date
* TB-23_receipe.md : fix the bugs of the 2026-12-14 review and apply the decisions
* TB-21_completion-detection.md : collective win when all the cells are checked (`grid:completed`)
* TB-12_toast-notifications.md : toast popups for grid actions and API errors
* TB-18_docker-deployment.md : docker compose with PostgreSQL, backend and frontend
* TB-19_app-security-hardening.md : CORS, OWASP Top 10 review and fixes

## In review

* TB-24_login-and-token-protection.md : limit login attempts, token expiry, hashed tokens (before going online)
* TB-11_accessibility.md : labels, keyboard, focus, colour contrast (WCAG 2.1 AA)
* TB-20_cell-order-mode.md : cells in a fixed order, or in a random order for each player
* TB-17_about-legal-contact.md : about, legal notice and contact pages (placeholders to replace before going online)
* TB-16_auto-cleanup-admin.md : automatic cleanup of the old data, and its admin page

## In progress

* TB-26_hosting-firebase-cloud-run.md : put the application online, with a backend billed by use
* TB-05_play-grid.md
    - view
    - update isChecked
    - sockets

## Todo

### Priority high
* fix creator issue ? is it done ?
* TB-06_archive-grid.md : archive a grid without deleting it
* TB-07_grid-join-settings.md : grid settings, join with link or with approval
* TB-08_add-participants.md : add and manage participants list
* TB-09_realtime-grid-sync.md : update grid in real time with sockets
### Priority medium
* TB-10_handle-unregistered-users.md : handle un-registred users
### Priority low
* TB-13_add-tests.md : add tests
* TB-25_production-settings-and-dependencies.md : safe default settings, scan of the Java dependencies (vue-i18n 11 is done)

## Future Enhancements (AI generated, not priorized)

- Add authentication and authorization
- Implement pagination and sorting
- Add API documentation (Swagger/OpenAPI)
- Add audit logging
- Add transaction management
- Add validation groups
- Add DTO pattern for API responses
- Add comprehensive unit and integration tests
- grid reset to replay
- shuffle cells before starting the game
