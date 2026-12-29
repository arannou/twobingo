# Testing Strategy

This document defines the testing approach for Twobingo, referenced by `TB-13_add-tests.md` and any other
spec that requires test coverage, to avoid repeating testing scope/tooling in every file.

## Backend (Java / Spring Boot)

- Unit tests with JUnit 5 and Mockito for services and business logic.
- Integration tests with `@SpringBootTest` for controllers and repositories (H2 in-memory DB, schema created by
  the Liquibase changelog, profile `test`).
- Location: `src/test/java/com/...`, mirroring the `src/main/java` package structure.
- See `agents/skills/spring-boot-testing/SKILL.md` for detailed patterns used by the agentic assistant.

## Frontend (Vue.js)

- Unit tests with Vitest for components, stores (Pinia) and services.
- See `agents/skills/unit-test-vue-pinia/SKILL.md` for detailed patterns used by the agentic assistant.
- Accessibility: `frontend/src/__tests__/accessibility.spec.js` audits the main pages with axe. Add new pages to it. The
  colour contrast is not checked, because jsdom does not draw the page.

## Linters and continuous integration (TB-24)

GitHub Actions (`.github/workflows/ci.yml`) runs on each pull request, and on `main`:

| Job | Steps | Same checks on your computer |
|-----|-------|------------------------------|
| Backend (Java 25) | Checkstyle, tests, package | `mvn checkstyle:check`, `mvn clean package` |
| Frontend (Node 25) | ESLint, tests, build | in `frontend/`: `npm run lint`, `npm test`, `npm run build` |

The linters only have the rules that find mistakes, and some rules of `CLAUDE.md` (no `System.out`, no `v-html`). They do not
check the formatting of the code. The rules are in `checkstyle.xml` and `frontend/eslint.config.js`.

## Scope

New features should at minimum cover:
- Happy path of the main use case.
- Access control / validation errors (rejected input, unauthorized access).
- Edge cases explicitly listed in the feature's "Acceptance criterias".

## Out of scope (for now)

- End-to-end browser tests (e.g. Playwright) are not yet set up; see
  `agents/instructions/playwright-typescript.instructions.md` for future reference if introduced.
