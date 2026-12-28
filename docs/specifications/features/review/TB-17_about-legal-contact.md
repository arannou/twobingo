# Description

**Priority**: Low (see [ROADMAP.md](../../ROADMAP.md))

## As

A visitor or user

## I want

to access "About", legal notices and a contact page

## So that

I understand what Twobingo is and how to reach support

# Functionnal details

Add static pages/routes: "About" (summarizing the concept from
[specifications.md](../../specifications.md)), "Legal notice" and "Contact". Link them from the
application footer, available on both authenticated and unauthenticated views.

Decisions 2026-12-23:

- The texts call the owner of the site "The publisher", without a name.
- The contact options (email address, form...) are placeholders for now, easy to find: `[CONTACT_EMAIL]` and
  `[HOSTING_PROVIDER]`.
- The owner must be reminded of these placeholders in each review, until they are replaced (see `CLAUDE.md`).

# Acceptance criterias

- Frontend compiles, builds and runs without errors.
- About, Legal and Contact pages are reachable from the footer on every page.
- Content is reviewed and approved before release (placeholder text is not acceptable for release: the placeholders
  above must be replaced before the site is online).

# Implementation

- Routes `/about`, `/legal` and `/contact`, linked from `AppFooter.vue`, which is displayed on every page.
- The texts are in the `staticPages` block of the two locale files. The placeholders are there too, once per language.
- The "Personal data" part of the legal notice describes what the code does today. Update it when the saved data changes,
  above all with TB-16 (automatic deletion).
- Still to do before going online: replace the placeholders and approve the texts.
