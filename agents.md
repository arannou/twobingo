# Agent Instructions
## General Rules
The whole project is coded and documented in english. To be understood even by non-native speakers, the vocabular and phrases are B1 level.
- Do not avoid errors and warnings by adding complex configuration, fix the root problem
- Ask if not sure, during daily meeting
- feature branch must not avoid to contain more than 10000 changed lines or 10 commits, tell it in the daily meeting if this limit is reached and wait for instructions
### Frontend coding style
- Use standalone components.
- Never use any.
### Backend coding style
- Use DTOs
- Use distinct exceptions with relevant messages and error codes, handled in a GlobalExceptionHandler that extends ResponseEntityExceptionHandler
- Log with a logger
- Java is a verbose language, and a single thing can be done in numerous ways. Keep it simple
- business logic in /services
## Architecture
- API calls go through dedicated services.
- Components must remain presentational.
## Testing
- Every feature must include unit tests.
- Coverage target: 80%.
- Acceptance criteria mandatory
## Forbidden Patterns
- Direct HttpClient calls from components.
- Nested subscriptions.
- Mutable shared state.
## Versionning
### Commit Messages
Follow Conventional Commits (50 characters max):
- feat:
- fix:
- refactor:
- test:
### Branch names
Follows specifications filename, <identifier>_<feature-description> like TB-01_basic-backend-api
## Workflow
Developer Agent may only work on one task.
Reviewer Agent cannot modify code.
Tester Agent cannot modify requirements.
Architecture Agent cannot write implementation code.
