# Description

**Priority**: High, before the site is online (decision 2026-12-29)

## As

The product owner

## I want

the backend on Spring Boot 4.2

## So that

the application still receives free security fixes

# Functionnal details

Spring Boot 3.5 has no free security fix any more. 4.2 is the newest version, with free fixes until the end of 2027 (date
found in several articles, not checked on the site of Spring). 4.0 stops at the end of 2026 and 4.1 in the middle of 2027.

Nothing changes for the players.

# Result of the trial (2026-12-29)

`main` was upgraded from 3.5.16 to 4.2.1 in a temporary copy. No code was kept.

- **Tests**: the 277 backend tests pass, with Java 21.
- **Packaged jar with PostgreSQL 16**: it starts on a database created by the version 3.5. Login, reading a grid, checking a
  cell and its live update (WebSocket and polling) give the same results as before. The login limit ignores a false
  `X-Forwarded-For` address, as before.

The changes were small:

| File | Change |
|------|--------|
| `pom.xml` | `starter-web` becomes `starter-webmvc`, `starter-test` becomes `starter-webmvc-test`, `liquibase-core` and `gson` become their Spring Boot starters, and `spring-boot-h2console` is added for the `dev` profile |
| `TwobingoApplication.java` | New package of `@EntityScan` |
| `SecurityConfig.java` | `ObjectMapper` comes from Jackson 3 (`tools.jackson.databind`) |
| 4 test classes | New package of `@AutoConfigureMockMvc` |

Main libraries: Spring Framework 7.1, Tomcat 11, Hibernate 7.4, Liquibase 5, Netty 4.2, Jackson 3.1.

# Plan

1. Merge pull request #25 first, then remove its five library versions from `pom.xml`: they are for Spring Boot 3.5.
2. Do the changes of the table, in one pull request.
3. Replace `server.forward-headers-strategy`, which is deprecated in 4.2, by the new property. It is in
   `application.properties`, `application-cloudrun.properties`, `docker-compose.yml` (as an environment variable) and
   `deployment.md`. **It protects the login limit** (TB-24): test it with and without a proxy.
4. Start once with `spring-boot-properties-migrator` to find the other renamed properties, then remove it.
5. Test again with the real tools, as in the acceptance criterias.

# Risks

- **Liquibase 5** updates the real database. Make a copy of the database before the first start.
- **Netty 4.2**: `netty-socketio` was made for Netty 4.1. The live updates worked in the trial, but not under load.
- Going back to 3.5 on a database already used by 4.2 was not tested.

# Acceptance criterias

- All the backend tests pass with Java 25.
- The application starts on a copy of an existing database, and an account can still log in.
- The live updates work, with WebSocket and with polling.
- The login limit works behind the proxy of Docker, and a client cannot choose its address.
- The `backend` and `cloudrun` images start. The H2 console works only with the `dev` profile.
- No deprecated property is reported at startup.
