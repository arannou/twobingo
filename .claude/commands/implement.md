---
description: Implement a written specification with the appropriate Vue or Java developer agent.
---
Specification: $ARGUMENTS

1. Check branch and working tree. If on main/master, stop and ask for a feature branch.
2. Read the specified file and confirm it is readable.
3. Determine the primary implementation stack from the specification and the relevant project files:
   - Use `vue-developer` for Vue 3, TypeScript, and frontend tasks.
   - Use `java-developer` for Java and Spring Boot tasks.
   - For a task spanning both stacks, choose the agent for the primary implementation. If neither stack is primary or the scope cannot be split safely, ask for clarification before delegating.
4. Extract acceptance criteria and make a short plan.
5. Delegate implementation to the selected developer agent, keeping the scope limited.
6. Avoid duplicate repository analysis; review the delegated report and checks.
7. Do not commit, push, create PR, merge, or deploy unless explicitly requested.
8. Report status, files, checks, and risks concisely.
9. When a feature file is completed, move it in a /done folder, respecting given workflow.
10. If a decision or answer is required, write it in a file with header <date - time>.