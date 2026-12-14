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

# Acceptance criterias

- Each OWASP Top 10 category listed in [security.md](../../../technical/security.md) has been reviewed.
- Identified findings are documented and either fixed or tracked as new backlog items.
- CORS configuration is restricted to known frontend origins (no longer `*`) in production configuration.
