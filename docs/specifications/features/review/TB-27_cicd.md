# Description

**Priority**: Medium (see [ROADMAP.md](../../ROADMAP.md))

## As

A developper

## I want

a cicd in the project to automaticaly run linters, tests and other future deploment tasks

## So that

the code quality improves

# Functionnal details

lint + tests for backend and frontend when a PR is open.

# Acceptance criterias

- github actions are triggered and succeeds

# Implementation

- `.github/workflows/ci.yml`: two jobs, backend and frontend, on each pull request and on `main`. See
  [testing-strategy.md](../../../technical/testing-strategy.md#linters-and-continuous-integration-tb-27).
- Linters added: Checkstyle (backend) and ESLint with the Vue rules (frontend). The problems they found are fixed. The
  behaviour of the application did not change.
- The workflow can only read the repository, and uses no secret.

## Not covered

- No deployment task: the first deployment of TB-26 must be done before.
- A red check must block the merge (decision 2026-12-29). The owner adds the rule on `main` in the settings of GitHub, after
  this workflow is on `main`: before, the other pull requests would wait for checks that do not exist for them.
