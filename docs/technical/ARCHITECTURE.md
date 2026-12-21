# Architecture

## Backend Overview

This repository contains the backend service for Twobingo, including:
- REST API controllers
- Service layer for business logic
- JPA repositories for data access
- Domain models for `Grid`, `User`, `Cell`, and `Participation`

## Backend Structure

```
src/
├── main/
│   ├── java/com/twobingo/
│   │   ├── app/               # Main Spring Boot application
│   │   ├── controller/        # REST API controllers
│   │   ├── dto/               # Request and response objects
│   │   ├── exceptions/        # Coded exceptions and GlobalExceptionHandler
│   │   ├── model/             # JPA entity models
│   │   ├── repository/        # Spring Data JPA repositories
│   │   └── service/           # Business logic services
│   └── resources/
│       └── application.properties # Application configuration
└── test/                      # Unit tests
```

Errors are sent to the clients as `{ "code": "E005-pseudo-used", "message": "..." }` and translated by the
frontend: see [error-codes.md](error-codes.md).

Security rules and the list of accepted known risks: see [security.md](security.md#known-risks).

## Technology Stack

- Java 25
- Spring Boot 3.5
- Spring Web
- Spring Data JPA
- PostgreSQL
- H2 (optional for local testing)
- Maven

## Frontend Overview

TODO

## Frontend Structure

TODO

### Toast notifications (TB-12)

Short popups that confirm a user action or report an API error.
- Store: `frontend/src/stores/toasts.js` (`useToastStore`): `success(message)`, `error(message)`, `dismiss(id)`.
  A toast is removed after `TOAST_DURATION` (4 s); pass `0` as duration to keep it until the user closes it.
- Component: `frontend/src/components/NotificationDisplay.vue`, mounted once in `App.vue`
  (`aria-live="polite"`, error toasts have `role="alert"`).
- The caller gives an already translated text: `t('toast.gridCreated', { name })` for a success, and
  `err.message` for an API error (already translated from its error code, see [error-codes.md](error-codes.md)).
- Used today by `GridEditor.vue` (create, save) and `GridCard.vue` (delete, archive, unarchive).
  Form validation errors stay in the form.

## Frontend stack

- Vue.js
- Vite
- Sass
- i18n
- socket.io-client
- pinia
