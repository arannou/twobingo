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
│   │   ├── model/             # JPA entity models
│   │   ├── repository/        # Spring Data JPA repositories
│   │   └── service/           # Business logic services
│   └── resources/
│       └── application.properties # Application configuration
└── test/                      # Unit tests
```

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
