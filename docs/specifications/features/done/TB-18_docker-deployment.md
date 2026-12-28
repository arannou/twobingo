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

# Implementation

Done on 2026-12-21. Details, variables and checks: [deployment.md](../../../technical/deployment.md#target-setup).

- `docker-compose.yml` and `.env.example` at the repository root.
- Backend image: `Dockerfile` and `.dockerignore` at the repository root.
- Frontend image: `frontend/Dockerfile`, `frontend/.dockerignore`, `frontend/nginx.conf`.

Limits:
- The frontend URLs of the API and of Socket.io are still written in the code (`http://localhost:8081`,
  `http://localhost:9092`), so the browser must run on the Docker host. See the decision of 2026-12-20 #2.
- No HTTPS: put a reverse proxy in front of the frontend for a public deployment (hosting is out of scope).
