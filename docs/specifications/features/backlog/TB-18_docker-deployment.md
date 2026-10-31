# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

## As

A developer or operator

## I want

a Docker-based setup for the whole application

## So that

I can deploy and run Twobingo consistently across environments

# Functionnal details

Follow [deployment.md](../../../technical/deployment.md) for the target architecture (backend, frontend,
PostgreSQL containers) and configuration rules (environment variables, no committed secrets).

# Acceptance criterias

- A `docker-compose.yml` at the repository root starts backend, frontend and PostgreSQL together.
- The application is reachable and fully functional once started via `docker compose up`.
- Required environment variables are documented in a `.env.example` file.
