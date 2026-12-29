# 29 dec 2026

## Done

| Item | Result |
|------|--------|
| TB-27 CI | Linters, tests and build on each pull request. In review (pull request #29). |
| TB-28 design | Playful design for phone and desktop. In review. See [TB-28](../features/review/TB-28_design-review.md). |
| TB-29 Spring Boot 4 | Plan written, after a successful trial. See [TB-29](../features/backlog/TB-29_spring-boot-4.md). |

## Decisions

1. **TB-28: is it the style you want?** Answer: yes.
2. **TB-27: must a red check block the merge?** Answer: yes. **To do by the owner**, after pull request #29 is merged: add the
   rule on `main` in the settings of GitHub, with the checks `Backend` and `Frontend`.
3. **Rename the two new specifications, because TB-24 and TB-25 were used twice?** Answer: yes.
   **Applied:** `TB-24-cicd` is now TB-27, and `TB-25-design-review` is now TB-28.
4. **Plan the upgrade to Spring Boot 4, and turn on the Dependabot alerts?** Answer: yes. The plan is TB-29. **To do by the
   owner**: turn on the alerts in the settings of GitHub.
5. **Should an account stay logged in on several devices?** (question of pull request #26) Answer: no. A login on a second
   device still ends the first session.

## Decisions needed

Still open from [2026-12-24](./decisions-2026-12-24.md): the placeholders of TB-17.
