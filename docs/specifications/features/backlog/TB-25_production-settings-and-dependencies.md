# Description

**Priority**: To decide (proposed: medium, before a public deployment)

## As

The product owner

## I want

safe default settings and up-to-date dependencies

## So that

a deployment without `docker-compose.yml` is not open by mistake

# Functionnal details

Findings of the OWASP review of 2026-12-22 (see [security.md](../../../technical/security.md)):

- `application.properties` has development settings: H2 console, DEBUG/TRACE logs with the SQL parameters (they can
  hold tokens), stack traces on demand. Move them to a `dev` profile (decision 2026-12-20 #3).
  **Done** on 2026-12-23.
- `vue-i18n` 10 has known advisories, fixed in version 11 (major upgrade). **Done** on 2026-12-23.
- `@vue/test-utils` brings development-only packages with advisories. `npm audit` proposes an older version: wait
  for a fix of the package.
- Scan the Java dependencies with an advisory database (for example OWASP Dependency-Check or Dependabot).
  **Partly done** on 2026-12-25: no scan, but a manual search for the main libraries. Tomcat, Netty, Jackson, the
  PostgreSQL driver and commons-lang3 are upgraded in `pom.xml`. Still to do: a real scan, and the end of the open source
  support of Spring Boot 3.5 (see [decisions](../../decisions/decisions-2026-12-25.md)).

# Acceptance criterias

- Without a profile, the application starts without the H2 console, SQL parameter logs and stack traces.
- `npm audit --omit=dev` reports no high or critical advisory.
- The Java dependencies are scanned, and the findings are fixed or documented.
