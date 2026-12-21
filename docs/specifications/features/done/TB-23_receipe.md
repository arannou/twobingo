# Description

**Priority**: Highest

**Status**: Done (decision 2026-12-19 #3). Future work is covered by another recipe.

## Objective

Consider answers in decicions files. Consider last code review. Fix found bugs

# Acceptance criterias

- Frontend compiles, builds and runs without errors.
- Automated accessibility audit (e.g. axe/Lighthouse) reports no critical/serious violations on main pages
  (dashboard, grid creation, grid play view).
- All interactive elements are reachable and operable via keyboard only.
- doc is updated

# Result

- All the findings of the last review ([review-2026-12-14](../../../reviews/review-2026-12-14_agentic-specs.md)) are
  fixed: P1-1 in commit `0c89f3f`, P2-1 and P3-1 to P3-3 as TBBUG-010 to TBBUG-013 (see [docs/bugs](../../../bugs/README.md)).
- All the answers of the decision files up to 2026-12-19 are applied.
- The accessibility criteria above were copied from TB-11 and are not part of TB-23: they stay in
  [TB-11](../backlog/TB-11_accessibility.md) (decision 2026-12-19 #3).
