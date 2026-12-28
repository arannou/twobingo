# 20 dec 2026

## Done

| Item | Result |
|------|--------|
| TB-19 (part): CORS restricted to known origins | The REST API and the Socket.io handshake accept only the origins of `twobingo.cors.allowed-origins` (environment variable `TWOBINGO_CORS_ALLOWED_ORIGINS`). No `*` any more. The datasource credentials can be set with `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`. See [security.md](../../technical/security.md#transport--configuration) and [deployment.md](../../technical/deployment.md). TB-19 stays in the backlog: the OWASP review is not done yet. |

PR #11 (TB-21) was still open, so today's work does not touch the grid play code.

## Decisions needed

1. **Production origin.** The default list only has the local development origins
   (`http://localhost:5173`, `http://localhost`, `http://localhost:80`). What is the production frontend URL?
   It must be set in `TWOBINGO_CORS_ALLOWED_ORIGINS` (and later in the `.env.example` of TB-18).
2. **Frontend URLs.** The frontend still has `http://localhost:8081` (API) and `http://localhost:9092` (sockets)
   in `services/api.js` and `services/notificationCenter.js`. Should they move to Vite environment variables
   (`VITE_API_URL`, `VITE_SOCKET_URL`) now, or with TB-18 (Docker)?
3. **Development settings in `application.properties`.** It has the H2 console enabled, DEBUG/TRACE logs (the
   SQL parameters are logged) and `server.error.include-stacktrace=on_param`. These are not safe in production.
   Move them to a `dev` profile (`application-dev.properties`) as part of TB-19?
