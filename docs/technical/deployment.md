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

Environment variables already read by the backend:

| Variable | Property | Default (local development) |
|----------|----------|-----------------------------|
| `DB_URL` | `spring.datasource.url` | `jdbc:postgresql://localhost:5432/twobingo` |
| `DB_USERNAME` | `spring.datasource.username` | `postgres` |
| `DB_PASSWORD` | `spring.datasource.password` | `1234` (local only, always set it outside of local development) |
| `TWOBINGO_CORS_ALLOWED_ORIGINS` | `twobingo.cors.allowed-origins` | `http://localhost:5173,http://localhost,http://localhost:80` |
| `TWOBINGO_ADMIN_USERNAME` | `twobingo.admin.username` | none: no admin account |
| `TWOBINGO_ADMIN_PASSWORD` | `twobingo.admin.password` | none: no admin account |
| `TWOBINGO_CLEANUP_ENABLED` | `twobingo.cleanup.enabled` | `true` |

`TWOBINGO_CORS_ALLOWED_ORIGINS` is the comma separated list of the frontend origins (scheme, host and port, for
example `https://twobingo.example.com`). It is used for the REST API and for the Socket.io handshake, see
[security.md](./security.md#transport--configuration).

### Admin account and cleanup

The admin account (TB-16) needs both variables. The application does not start when the password is weak (same rules as the
other passwords, 54 characters or less) or when a normal user already has the username. To change the password, change the
variable and restart. The admin opens `/admin/cleanup` from the user menu.

Every day at 4:00 and at start, at most once per day, the archived grids without activity for 12 months and the accounts
without activity for 2 years are **deleted permanently**, with all the grids of these accounts.
`TWOBINGO_CLEANUP_ENABLED=false` turns it off.

### Profiles

`application.properties` has safe settings for every environment. The development settings (H2 console, SQL logs with
their parameters, stack traces) are in `application-dev.properties` (TB-25). `mvn spring-boot:run` uses the `dev`
profile; the packaged jar and Docker do not. In an IDE, set `SPRING_PROFILES_ACTIVE=dev`. Never use `dev` online.

## One address for the site, the API and the sockets

The frontend calls `/api/...` and `/socket.io/` on its own address (decision 2026-12-23). nginx (`frontend/nginx.conf`)
or, in development, Vite (`vite.config.js`) forwards them to the ports 8081 and 9092 of the backend.
With another address for the backend (Cloud Run), build the frontend with `VITE_BACKEND_URL=https://...` (TB-26).
`TWOBINGO_CORS_ALLOWED_ORIGINS` must still contain the address of the site: the Socket.io handshake checks it.

## Reverse proxy

The limits of login, register and join attempts (TB-24) use the IP address of the client. Behind a reverse proxy (nginx, Caddy), all the connections
come from the proxy, so all the players would share one address: 5 wrong passwords from anybody would block this
username for everybody, and only 3 anonymous players could join a grid every 15 minutes. The backend must then read `X-Forwarded-For`, but only from this proxy. `docker-compose.yml` does it
for its nginx, which has the fixed address `172.28.0.10`. For another proxy, add to the backend environment:

```bash
SERVER_FORWARD_HEADERS_STRATEGY=native
# regular expression of the proxy address, for example 172.18.0.5
SERVER_TOMCAT_REMOTEIP_INTERNAL_PROXIES=172\.18\.0\.5
```

- Always set the exact proxy address: the default value of Tomcat trusts all the private networks.
- The proxy must add the client address to `X-Forwarded-For` (nginx: `$proxy_add_x_forwarded_for`, Caddy does it), and
  the backend port must not be reachable without the proxy.
- With a second proxy in front of nginx (for example Caddy for HTTPS), the regular expression must match both proxies.
- Without a proxy, keep the default (`none`): the header is ignored.
- Check it after the deployment: a failed login writes `Failed login for username '...' from <address>` in the log. It
  must be the address of the player, not the one of the proxy or of the Docker network.

## Target setup

Implemented by [TB-18](../specifications/features/done/TB-18_docker-deployment.md).

```bash
cp .env.example .env        # then set POSTGRES_PASSWORD (required)
docker compose up --build   # or -d to run in the background
```

Then open `http://localhost` (or `http://localhost:<FRONTEND_PORT>`). Stop with `docker compose down`. The database
is kept in the `postgres-data` volume; `docker compose down -v` deletes it.

### Files

| File | Role |
|------|------|
| `docker-compose.yml` | Starts the 3 services: `postgres`, `backend`, `frontend`. |
| `.env.example` | The variables of `docker-compose.yml`, with their default values. Copy it to `.env` (ignored by git). |
| `Dockerfile` (root) | Backend image. Stage 1 builds the jar with Maven and Java 25 (tests are skipped: they run in development). Stage 2 runs the jar with a Java 25 JRE, as a non-root user. |
| `.dockerignore` (root) | Only `pom.xml` and `src/` go to the backend build. |
| `frontend/Dockerfile` | Frontend image. Stage 1 runs `npm ci` and `npm run build`. Stage 2 serves `dist/` with nginx. |
| `frontend/nginx.conf` | Sends unknown paths to `index.html` (Vue router history mode), forwards `/api` and `/socket.io` to the backend, caches `/assets/` for one year, never caches `index.html`. |

### Services

| Service | Image | Port on the host | Notes |
|---------|-------|------------------|-------|
| `postgres` | `postgres:17-alpine` | none | Data in the `postgres-data` volume. Health check with `pg_isready`. |
| `backend` | built from `Dockerfile` | none | Starts when the database is healthy. Liquibase creates or updates the tables at start. Health check: `GET /api/twobingo/health`. |
| `frontend` | built from `frontend/Dockerfile` | `FRONTEND_PORT` (80) | Starts when the backend is healthy. Forwards `/api` and `/socket.io` to it. |

### Environment variables

Set in `.env` (see `.env.example`):

| Variable | Default | Used for |
|----------|---------|----------|
| `POSTGRES_PASSWORD` | none, required | Password of the database user. `docker compose` stops with an error if it is missing. |
| `POSTGRES_DB` | `twobingo` | Database name. |
| `POSTGRES_USER` | `twobingo` | Database user. |
| `FRONTEND_PORT` | `80` | Port of the web site on the host. |
| `TWOBINGO_CORS_ALLOWED_ORIGINS` | `http://localhost` | Frontend origins allowed to call the API (TB-19). It must match the URL opened in the browser. |
| `TWOBINGO_ADMIN_USERNAME`, `TWOBINGO_ADMIN_PASSWORD` | empty | Admin account (TB-16). In `.env`, write a password with a `$` between single quotes. |
| `TWOBINGO_CLEANUP_ENABLED` | `true` | Automatic cleanup of the old data (TB-16). |

`docker-compose.yml` gives the database settings to the backend with the standard Spring Boot variables
`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`. Spring Boot reads them
before `application.properties`, so no property file changes.

Spring Boot DevTools is not in the packaged jar.

### Checked

On 2026-12-21 (again after merging `main` with TB-21 and TB-12), on an empty PostgreSQL 17 database: the 16 Liquibase
changesets ran, the 3 services became healthy,
register, login, grid creation and list worked through the API, the CORS preflight answered
`Access-Control-Allow-Origin: http://localhost`, the Socket.io handshake answered, a deep link such as `/grids/12` answered `index.html`, and in a browser
the login page and the dashboard (with the new grid) worked.

## Hosting online

Chosen on 2026-12-23: Firebase Hosting, Cloud Run and Neon, see [hosting-cloud-run.md](./hosting-cloud-run.md). Options and
costs: [hosting-study.md](./hosting-study.md).

## Out of scope

- CI/CD pipeline automation and cloud hosting choice are not yet decided and are out of scope of this
  document.
