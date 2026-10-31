# Deployment

This document centralizes deployment-related decisions, referenced by `TB-18_docker-deployment.md`.

## Components to containerize

- Backend: Spring Boot app (see [ARCHITECTURE.md](./ARCHITECTURE.md)), built as a jar, run in a JDK 25 image.
- Frontend: Vue/Vite app, built as static assets, served by a lightweight web server (e.g. nginx).
- Database: PostgreSQL, used instead of the local H2 database for any non-local environment.

## Configuration

- All environment-specific values (DB credentials, Socket.io host/port, see
  [NOTIFICATIONCENTER.md](../../NOTIFICATIONCENTER.md)) must be externalized as environment variables,
  never hardcoded in `application.properties` or frontend `.env` files committed to the repository.

## Target setup

- A `docker-compose.yml` at the repository root should orchestrate: `backend`, `frontend`, `postgres`.
- Document required environment variables in a `.env.example` file.

## Out of scope

- CI/CD pipeline automation and cloud hosting choice are not yet decided and are out of scope of this
  document.
