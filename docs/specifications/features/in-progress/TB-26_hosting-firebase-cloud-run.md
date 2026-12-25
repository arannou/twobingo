# Description

**Priority**: High (decision 2026-12-23)

## As

The product owner

## I want

to put Twobingo online with a free frontend and a backend billed by use

## So that

it costs nothing, or very little, when nobody plays

# Functionnal details

Decision 2026-12-23: **Firebase Hosting + Google Cloud Run + Neon**, option D of the
[hosting study](../../../technical/hosting-study.md). Up to 30 seconds of loading after a pause is accepted, with a loading
screen.

| Story of the study | State |
|--------------------|-------|
| Backend address (`VITE_BACKEND_URL`) | Done |
| One port for the backend | Done: image `cloudrun` |
| Socket only when playing | Done: play page only, closed after 5 minutes in a hidden tab |
| Waiting message | Done: loading screen, with "Try again" after 90 seconds |
| Sleeping database | Done: `cloudrun` profile |
| Deploy on Firebase and Cloud Run | Files and [guide](../../../technical/hosting-cloud-run.md) done. **The first deployment is to do**, with the accounts of the owner |
| Backups | Done: daily copy, last 7 kept, see the [guide](../../../technical/backup.md). To set up with the accounts of the owner |

# Acceptance criterias

- Without `VITE_BACKEND_URL`, the site and the API share the same address, as before (Docker, development).
- After a pause, the loading screen is displayed until the server answers. What the user typed is kept.
- When the server does not answer in 90 seconds, the user can try again.
- A creation is never sent twice.
- No socket is open outside of the play page, or in a tab hidden for more than 5 minutes. When the tab is visible again, the
  missed changes are displayed.
- The database can sleep while the backend runs, and a cut connection gives no error to the user.
- A client cannot choose the address used by the attempt limits (TB-24).
- The database is copied every day. A failed copy never deletes a good one, and a copy was restored once.
- The checks of the guide pass on the real services.
