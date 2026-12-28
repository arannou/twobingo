---
description: Create a factual sprint review from Git history and available GitHub/CI/spec evidence.
---
Sprint period or label: $ARGUMENTS
Gather only relevant commit/PR/issue/spec/CI evidence available locally or through configured integrations. Do not scan the whole codebase or modify any data. Delegate synthesis to sprint-reviewer. If dates/identifier are ambiguous, ask. Return concise sections: goal, delivered, partial, not delivered, quality, debt, risks, next priorities.
Write the review in a dedicated file under /docs/spint-reviews