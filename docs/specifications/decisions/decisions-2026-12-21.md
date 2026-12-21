# 21 dec 2026

## Done

| Item | Result |
|------|--------|
| TB-18 Docker deployment | `docker compose up --build` starts PostgreSQL 17, the backend and the frontend (nginx). Variables in `.env.example`. See [deployment.md](../../technical/deployment.md#target-setup) and [TB-18](../features/done/TB-18_docker-deployment.md). First run of the Liquibase changelog on a real (empty) PostgreSQL database: the 15 changesets pass. |

PR #11 (TB-21), #12 (TB-19) and #13 (TB-12) were still open. Today's work only adds new files and documentation,
it does not touch their code. `docker-compose.yml` uses the standard `SPRING_DATASOURCE_*` variables, so it works
with or without PR #12; it already sets `TWOBINGO_CORS_ALLOWED_ORIGINS`, used once PR #12 is merged.

## Decisions needed

1. **Frontend URLs** (same as 2026-12-20 #2). In Docker, the browser still calls `http://localhost:8081` and
   `http://localhost:9092`, so the setup only works when the browser runs on the Docker host. Proposal: build the
   frontend with `VITE_API_URL` / `VITE_SOCKET_URL`, or let nginx forward `/api` and `/socket.io` to the backend
   (one origin, no CORS needed, backend ports not published). Which one?
2. **Anonymous socket on the login page.** Before login, the frontend opens a socket without token. The server
   refuses it (expected), and the browser console then shows a CORS error on the next polling request. It is
   harmless, but noisy. Should the frontend open the socket only when it has a token?
