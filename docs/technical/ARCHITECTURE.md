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

## Frontend stack

- Vue.js
- Vite
- Sass
- i18n
- socket.io-client
- pinia
