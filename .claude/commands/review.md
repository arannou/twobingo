---
description: Read-only review of current branch changes against a base branch and optionally a spec.
---
Review scope: $ARGUMENTS
Check branch/status. Prefer diff against main; include uncommitted changes. Locate spec if named. Delegate findings to code-reviewer. Do not edit files or scan unrelated parts of the repo. Return actionable findings with priorities, verdict, and check/risk summary.
Write the review in a dedicated file under /docs/reviews