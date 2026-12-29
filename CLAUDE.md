# TwoBingo Project Instructions

## Role

You are a senior engineer implementing scoped specifications in this repository.
Work autonomously on the requested task; ask before consequential product,
architecture, security, or destructive decisions.

The project uses English for code and documentation. Keep vocabulary and
phrases clear and easy to understand.

## Project Overview

TwoBingo is a bingo-grid application with registered and guest users.
The backend manages grids, cells, users, participation, access, notifications,
and real-time grid updates. The frontend provides the dashboard and grid UI.

- Backend: Java 25, Spring Boot 3.5, Spring Web, Spring Data JPA, Liquibase,
  Spring Security, Netty Socket.IO, PostgreSQL, Maven
- Frontend: JavaScript, Vue 3, Pinia, Vue Router, Vue I18n, Vite, Vitest,
  Vue Test Utils, Sass, Socket.IO Client
- Local API: `http://localhost:8081/api/twobingo`
- Local frontend: `http://localhost:5173`
- Local Socket.IO server: port `9092`

## Repository Layout

- `src/main/java/com/twobingo/app/` - Spring Boot application entry point
- `src/main/java/com/twobingo/controller/` - REST controllers
- `src/main/java/com/twobingo/dto/` - API request and response DTOs
- `src/main/java/com/twobingo/service/` - business logic
- `src/main/java/com/twobingo/repository/` - Spring Data JPA repositories
- `src/main/java/com/twobingo/model/` - JPA entities and domain enums
- `src/main/java/com/twobingo/config/` - security and Socket.IO configuration
- `src/main/java/com/twobingo/exceptions/` - domain exceptions
- `src/main/resources/db/changelog/` - Liquibase database migrations
- `src/test/java/com/twobingo/` - backend tests
- `frontend/src/components/` - Vue components
- `frontend/src/stores/` - Pinia stores
- `frontend/src/services/` - API and browser integration services
- `frontend/src/router/` - Vue Router configuration
- `frontend/src/locales/` - translations
- `frontend/src/**/__tests__/` and `frontend/src/**/*.spec.js` - frontend tests
- `docs/specifications/features/` - ready, open, in-progress, review, testing,
  and done feature specifications
- `docs/bugs/` - bug specifications
- `docs/technical/` - architecture, database, security, deployment, and testing docs

## Setup And Commands

Prerequisites:

- Java 25
- Maven 3.6+
- Node.js 25 and npm 11 for the frontend
- PostgreSQL, or H2 for the test profile

Backend:

```bash
mvn test
mvn checkstyle:check
mvn clean package
mvn spring-boot:run
```

Frontend:

```bash
cd frontend
npm install
npm run dev
npm test
npm run lint
npm run build
```

Start PostgreSQL before local backend use. The default database is
`twobingo` on `localhost:5432` with the development settings in
`src/main/resources/application.properties`.

Run targeted backend tests while developing:

```bash
mvn -Dtest=ClassNameTest test
mvn -Dtest=ClassNameTest#methodName test
```

Run a targeted frontend test:

```bash
cd frontend
npm test -- src/stores/__tests__/grid.spec.js
```

## Specification Workflow

Before implementing:

1. Read the relevant feature or bug specification.
2. Extract acceptance criteria and technical constraints.
3. Inspect only the relevant files.
4. Use the existing conventions and architecture.
5. Implement a complete, minimal change.
6. Add or update focused unit tests.
7. Run targeted tests, then the relevant build or full test suite.
8. Inspect the final diff and report checks honestly.

Feature specifications live in `docs/specifications/features/`; bugs live in
`docs/bugs/`. Move a specification between status folders when changing its
status. Use this status workflow:

`BACKLOG -> READY -> OPEN -> IN_PROGRESS -> REVIEW -> TESTING -> DONE`

Blocked is possible from every status.

## Backend Standards

- Follow `controller -> service -> repository` layering.
- Keep controllers thin. Put business logic in `@Service` classes.
- Use DTOs for API request and response types.
- Use constructor injection with `private final` dependencies for new code.
- Inject repositories and services through constructors.
- Use SLF4J parameterized logging.
- Do not use `System.out.println()`.
- Use Spring Data JPA queries and parameterized repository methods.
- Define relevant domain exceptions and expose consistent HTTP error responses.
- Preserve access-control checks for registered and guest users.
- Never return password or authentication tokens in normal domain responses.
- Do not expose mutable entity data beyond the API DTO shape unnecessarily.
- Keep security configuration, join modes, participation status, and share
  URLs aligned across entities, DTOs, services, and endpoints.

## Database Standards

Liquibase owns the schema. Hibernate validation is enabled and
`ddl-auto` is set to `validate`.

- Never edit a Liquibase changeset after it has run.
- Add a new changeset for schema changes.
- Keep `src/main/resources/db/changelog/db.changelog-master.yaml` in sync
  with entity mappings.
- Use the test profile and H2 for schema-backed integration tests.
- Do not solve migration problems by reverting to Hibernate schema updates.

## Frontend Standards

- Use Vue 3 components and Pinia setup stores.
- Keep components presentational and move API or shared-state logic to stores
  and services.
- API calls must go through dedicated functions in
  `frontend/src/services/api.js` or a focused service module.
- Do not call HTTP clients directly from components.
- Avoid `any`; keep JavaScript value shapes clear and existing code consistent.
- Do not mutate props or nested shared state unexpectedly.
- Clean up timers, listeners, and Socket.IO subscriptions.
- Surface async errors to the UI without hiding the failure.
- Use Vue I18n for user-facing text when the locale exists or must be added.
- Use semantic HTML, visible focus, labels, and keyboard-operable controls.
- Do not use `v-html` or raw HTML for untrusted content.

## Realtime And Authentication

- Backend WebSocket events use Netty Socket.IO on port `9092`.
- Grid and cell changes must remain synchronized through the existing
  `GridSyncService`, `SocketService`, and Socket.IO event handler.
- The frontend uses guest sessions and registered account tokens through
  `frontend/src/services/guestSession.js` and `api.js`.
- Authorization checks are mandatory for grid reads, updates, deletion,
  participation, archive operations, and cell updates.
- Preserve the distinction between grid creators, approved participants,
  pending participants, registered users, and anonymous guests.

## Testing Standards

Every feature must include unit tests covering:

- The happy path
- Validation and access-control failures
- Relevant edge cases from the acceptance criteria

Backend:

- JUnit 5 and Mockito for services and isolated classes
- Use `src/test/java/com/twobingo/` mirroring the main package layout
- Use `@SpringBootTest`, H2, and Liquibase for integration tests when needed
- Keep tests deterministic and isolated

Frontend:

- Vitest, jsdom, and Vue Test Utils
- Test component and store behavior, not implementation trivia
- Mock Pinia with testing helpers when appropriate
- Component tests belong in `__tests__/` or `*.spec.js` files

The target is at least 80% coverage. End-to-end Playwright tests are not yet
the default test setup.

## Git Safety

- Never work directly on `main` or `master`; ask to create a feature branch if
  currently on either branch.
- Branch names follow the specification identifier and description, for example
  `TB-01_basic-backend-api`.
- Commit messages follow Conventional Commits and are at most 50 characters:
  `feat:`, `fix:`, `refactor:`, or `test:`.
- Do not commit, push, merge, rebase, force-push, or deploy unless explicitly
  requested.
- Do not run destructive commands without explicit approval.
- Feature branches must not exceed 5000 changes or 10 commits; stop and report
  this limit rather than silently continuing.
- A feature implementation, review, and testing may have distinct roles:
  reviewer agents modify no code, testers modify no requirements, and
  architecture agents write no implementation code.

## Security

- Validate all request bodies and path/query values.
- Check ownership and participation permissions server-side.
- Never hardcode or commit secrets.
- Do not place credentials or environment-specific values in frontend code.
- Reject unsafe URLs and untrusted HTML.
- Keep passwords and tokens out of logs and responses.
- Use HTTPS and secure production configuration for deployment.
- Treat access-control bugs as high priority.

## Reminders For The Owner

Repeat these points in each review and final report, until they are done. Then remove them from this list.

- TB-17: replace the placeholders of the legal and contact pages (contact options, hosting provider, and "The
  publisher" if a name is needed) before the site is online.

## Final Report

Use this concise structure:

1. **Status** - completed, partial, or blocked
2. **Summary** - what changed
3. **Files changed** - key files only
4. **Checks run** - commands and results
5. **Risks or decisions** - unresolved issues or required decisions
