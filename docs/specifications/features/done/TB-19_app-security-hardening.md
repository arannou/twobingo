# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

## As

The product owner

## I want

the application to follow security best practices

## So that

user data and the application itself are protected, per the
[Non Functional Requirements](../../../product/requirements.md) ("OWASP recommendations respected")

# Functionnal details

Audit the application against the checklist in [security.md](../../../technical/security.md) and fix
identified gaps. This spec is the umbrella for the overall security audit; specific, already-identified
gaps have their own dedicated specs (e.g. `TB-14_password-encryption.md`).

# Progress

- 2026-12-20: CORS restricted to known frontend origins (third acceptance criterion). REST API and Socket.io
  handshake use the list `twobingo.cors.allowed-origins` (`TWOBINGO_CORS_ALLOWED_ORIGINS`), the wildcard is
  refused, `@CrossOrigin("*")` removed from the controllers. The datasource credentials are read from
  `DB_URL` / `DB_USERNAME` / `DB_PASSWORD`. Tests: `AllowedOriginsTest`, `CorsConfigTest`.
  See [security.md](../../../technical/security.md#transport--configuration).
- 2026-12-22: review of each OWASP Top 10 category, see
  [security.md](../../../technical/security.md#owasp-top-10-review-2026-12-22-tb-19). Fixed: cells of other grids
  (TBBUG-014), input limits, password rules, socket message size, dependencies. Other findings are tracked in
  [TB-24](../backlog/TB-24_login-and-token-protection.md) and
  [TB-25](../backlog/TB-25_production-settings-and-dependencies.md).

# Acceptance criterias

- Each OWASP Top 10 category listed in [security.md](../../../technical/security.md) has been reviewed.
- Identified findings are documented and either fixed or tracked as new backlog items.
- CORS configuration is restricted to known frontend origins (no longer `*`) in production configuration.
