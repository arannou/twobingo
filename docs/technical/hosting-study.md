# Study: put Twobingo online at minimal cost

- **Date**: 2026-12-21, updated on 2026-12-23 with option D (free frontend, backend billed by use)
- **Goal**: find the cheapest way to run Twobingo on the internet for a small audience (tens of players), with HTTPS.
- **Status**: option D chosen on 2026-12-23. See [hosting-cloud-run.md](./hosting-cloud-run.md) and TB-26.
- **Input**: the Docker setup of [TB-18](../specifications/features/done/TB-18_docker-deployment.md), described in
  [deployment.md](./deployment.md).

> Prices change often. All the prices below were found on 2026-12-21, mostly through search results that
> quote the official pricing pages. Some come from third-party sites (marked **3P**), and some could not be
> verified at all (marked **unverified**). Check the provider's page again before paying.

## 1. What the application needs

| Part | Need |
|------|------|
| Backend | Spring Boot jar, Java 25, about 300 to 500 MB of RAM. Two ports: **8081** (REST API) and **9092** (Socket.io, long-lived WebSocket connections). |
| Frontend | Static files built by Vite (SPA). Unknown paths must answer `index.html` (Vue router history mode). |
| Database | PostgreSQL 13 or later, less than 1 GB. Liquibase creates the tables at start. |
| HTTPS | Needed online: browsers block `ws://` and `http://` calls from an `https://` page. |

### The main constraint: the second port

Most hosting platforms (PaaS) open **only one public HTTP port per service**: Render, Google Cloud Run, Heroku.
The Cloudflare proxy only forwards HTTPS on ports 443, 2053, 2083, 2087, 2096 and 8443, so not 9092.

**Done on 2026-12-23**: the frontend calls relative URLs (`/api/...` and `/socket.io/`), and the web server forwards them
to the backend. The backend ports are not public any more:

```
browser ──https──> Caddy or nginx (port 443)
                     ├── /            -> frontend static files
                     ├── /api/        -> backend:8081
                     └── /socket.io/  -> backend:9092 (WebSocket upgrade)
```

Benefits: one origin, one port, one HTTPS certificate. Options A and B can use this as it is. Option D needs some
more changes, see below.

## 2. Options

### Option A: one small VPS with the existing `docker compose`

A virtual server where we run `docker compose up -d`, plus **Caddy** as the front door (automatic Let's Encrypt
certificates, about 5 lines of configuration). Nothing else to learn, and the same setup as in development.

| VPS | Price per month | Size | Notes |
|-----|-----------------|------|-------|
| **Hetzner CAX11** (ARM) | about €6.49 (€5.99 + €0.50 IPv4), excl. VAT | 2 vCPU, 4 GB RAM, 40 GB | Java 25, Postgres and nginx all run on ARM64. EU data centers (Germany, Finland). Prices raised in 2026 (**3P**). |
| **Hetzner CX23** (x86) | about €5.99 (€5.49 + €0.50 IPv4), excl. VAT | 2 vCPU, 4 GB RAM, 40 GB | One source says it can not be ordered at the moment (**unverified**). |
| **OVHcloud VPS-1** | about €4 to €5, IPv4 included (euro price **unverified**) | 2 vCore, 4 GB RAM, 40 GB NVMe | EU (France). Unlimited traffic. |
| Scaleway STARDUST1-S | about €3.35 with IPv4 | 1 vCPU, **1 GB RAM** | Too small for Java and Postgres together. Often out of stock. |
| DigitalOcean | $6 (1 GB, too small), about $12 for 2 GB (**unverified**) | | More expensive for the same size. |
| Oracle Cloud Always Free (Ampere A1) | **€0** | Up to 2 to 4 OCPU, 12 to 24 GB (limit cut in 2026, **unverified**) | Free, but: a credit card is needed to sign up, free machines are often not available, and idle machines can be taken back. Not reliable. |

Total: **about €5 to €7 per month**, plus a domain name (about €10 per year).

Pros: cheapest reliable option. No sleep, no cold start, WebSockets work. Data stays in the EU. No change to the
Docker setup except Caddy.
Cons: we manage the server ourselves: system updates, firewall, **database backups** (for example a daily
`pg_dump` copied to another place, or the Hetzner backup option at +20% of the server price).

### Option B: PaaS platforms (no server to manage)

| Platform | Cost for Twobingo | Free tier | Second port | Main problem |
|----------|-------------------|-----------|-------------|--------------|
| **Fly.io** | about $4 to $8 (512 MB machine about $3 to $4 **3P**, managed Postgres "Developer" $4) | New free plan since Nov 2026, terms **unverified** | Yes (several services in `fly.toml`), a dedicated IPv4 may be needed (about $2, **unverified**) | Prices changed twice in late 2026. No compose: one app per image. |
| **Railway** | about $5 to $10 (Hobby plan $5, includes $5 of usage, billed by RAM and CPU used) | $1 of usage per month, services sleep when idle | HTTP domains + 1 TCP proxy per service | Cost varies with usage. Compose is imported as separate services. EU region needs the Hobby plan. |
| **Render** | about $13 (web service $7 with 512 MB, tight for Java, + Postgres $6) | Sleeps after 15 min (about 1 min to wake up). Free Postgres **is deleted after 30 days**. | **No**, one port | Free tier not usable; paid is twice the VPS price. |
| **Heroku** | about $10 to $12 (Basic $7 + Postgres $5) | None | **No**, one port | 512 MB is tight for Java. |
| **Northflank** | about $5 to $12 | Sandbox: 2 services + 1 database, **card needed** | Several ports (**unverified**) | |
| **Koyeb** | Pro $29 + usage (**3P**) | 1 small instance, sleeps after 1 h | **unverified** | New sign-ups reported restricted since Sep 2026. |
| **Google Cloud Run** | about €0 when it scales to zero | 2 million requests per month | **No**, one port | WebSockets are closed at the request timeout (max 60 min). Java cold starts. Socket.io keeps its rooms in memory, so several instances do not share them. Bad fit. |

### Option C: split, free services only

- Frontend on **Cloudflare Pages** (free, unlimited bandwidth, SPA fallback by default when there is no
  `404.html`). Netlify (free credits, then paused) and Vercel Hobby (non-commercial only) also work.
  GitHub Pages is not a good fit: no real SPA fallback (the `404.html` trick answers with a 404 status).
- Database on **Neon** free tier (1 GB, sleeps after 5 min idle and wakes up in less than a second, does not
  expire, EU region). Avoid Supabase free (paused after about 1 week of low activity) and Render free (deleted
  after 30 days). Aiven free (1 GB) is powered off after inactivity.
- Backend on Fly.io or Railway (see option B).

Total: **€0 to €5 per month**, but 3 accounts, 3 configurations, and each free tier can change or sleep. With the
frontend on another domain than the backend, CORS (TB-19, `TWOBINGO_CORS_ALLOWED_ORIGINS`) and two HTTPS URLs are
needed again.

### Option D: free frontend, backend billed by use (wish of 2026-12-23)

The frontend is on a free static host. The backend runs in a container that **stops when nobody uses it** and starts again
at the next visit. The database is a PostgreSQL that also sleeps.

```
browser ──https──> static host (free)         -> site (368 KB)
        ──https──> container host, port 443   -> /api/ and /socket.io/  (stops when nobody is connected)
                        └──> serverless PostgreSQL
```

#### Frontend: Firebase Hosting or GitHub Pages

| | Firebase Hosting | GitHub Pages |
|-|------------------|--------------|
| Price | Free up to 10 GB stored and 10 GB sent per month, then the site stops until the next month, or $0.15 per GB on the paid plan | Free for a public repository (this one is public) |
| Limits | A first visit loads about 100 to 400 KB: 10 GB is tens of thousands of visits | 1 GB site, 100 GB per month (soft limit) |
| Links such as `/join/<id>` | Yes: unknown paths can answer `index.html` | **No**: only the `404.html` trick, the page works but answers with a 404 status |
| Forward `/api` to the backend | Yes, but only to Google Cloud Run, and with a limit of 60 seconds per request | No |
| Use | No restriction found | Not for a commercial service |

**Firebase Hosting is the better choice**: invitation links are the main entry of the application, and they are deep links.
Cloudflare Pages (option C) is also correct.

The 60 second limit cuts long connections, so the sockets cannot safely go through Firebase. The browser must call the
backend directly, on its own address. This changes the decision of 2026-12-23 (one address for the site and the API) for
this option only; Docker and development keep one address.

#### Backend: what "billed by use" means here

An open WebSocket counts as use. Google writes that an instance with **any** open WebSocket is active and billed. Before
TB-26, the frontend opened a socket on **every page** when the user was logged in, so one forgotten tab on the dashboard kept
the backend running, and billed, day and night. Now only the play page opens one, and a hidden tab closes it.

So the cost depends on the **hours per month with at least one player connected**, not on the number of players.
Calculated for 1 vCPU and 1 GB of RAM, without tax, database and traffic:

| Hours with a player, per month | Google Cloud Run (Belgium) | Fly.io (Frankfurt) | Scaleway Containers (Paris) |
|--------------------------------|----------------------------|--------------------|-----------------------------|
| 30 h (1 h per day) | **$0** | $0.32 | €0 |
| 60 h (2 h per day) | $0 to $0.90 | $0.64 | about €0.20 |
| 100 h | $2.20 to $4.30 | **$1.10** | about €2.20 |
| 240 h (8 h per day) | $12 to $18 | **$2.50** | about €10 |
| 730 h (always on) | $47 to $64 | **$7.70** | about €38 |
| Free each month | 50 to 66 h | none found | 55 h |

Cloud Run has two prices ("request" and "instance" billing): the table gives both. Scaleway uses its price of January 2027.
Real bills are a bit higher: the container also runs for some minutes after the last player (15 minutes for Scaleway).

| | Google Cloud Run | Fly.io | Scaleway Containers | Railway |
|-|------------------|--------|---------------------|---------|
| Stops when unused | Yes | Yes (`autostop`) | Yes, after 15 min | Yes, 10 min without outgoing traffic |
| Minimum per month | $0 | $0 to about $2.70, sources disagree | €0, card needed | **$5** |
| Open sockets | Keep it running; closed after 60 min at most, the client connects again | **Do not keep it running**: a game can be cut for some seconds when Fly.io stops the machine | Up to 60 min per request; not confirmed for sockets | Not confirmed |
| Second port (9092) | No, one port: a small nginx next to the backend is needed | Yes | One port expected, not confirmed | See option B |
| Highest bill, one instance | about $64 | about $8 | about €38 | grows with use |

- **Cloud Run is the cheapest below about 57 hours per month**, and free below 50. Above, Fly.io is cheaper.
- Above about **135 hours per month** (4 to 5 hours per day), Cloud Run costs more than the VPS of option A.

#### Database

**Neon** fits: free plan with 100 compute hours per month, 1 GB (0.5 GB in some sources), sleeps after 5 minutes without a
query, wakes up in 0.5 second to a few seconds. Above the free plan: $0.106 per compute hour and $0.35 per GB, no minimum.
At the free limit, the database stops until the next month. The connections are cut when it sleeps: the connection pool
(HikariCP) must accept it. Google Cloud SQL is not billed by use: from about $8 per month, always on.

**Other databases** (compared on 2026-12-24, mostly from search results: check the prices again). Decision: **stay on Neon free,
with a daily copy** ([backup.md](./backup.md)).

| Database | Cost per month | Backups | Work | Remark |
|----------|----------------|---------|------|--------|
| **Neon free + daily copy** (chosen) | about €0 | 6 hours of history + 1 copy per day | Done | Up to one day of data can be lost |
| Neon Launch | about $2 to $7 for 60 h of play (estimate) | up to 7 days of history | None | The next step if one day is too much |
| Google Cloud SQL | about $8 + storage | Automatic, billed separately | Settings | Always on |
| Supabase free | €0 | None | Settings | Stops after one week without use. Paid plan: $25 |
| CockroachDB Basic | €0 within $15 of free use, card needed | Daily, retention not confirmed | Migrations and queries to test | Not a real PostgreSQL |
| Firestore | €0 within the free limits | Paid | Large: all the data access | No unique constraint, no Liquibase |
| SQLite + Litestream | some cents | Continuous copy | Medium | Recent data can be lost when the server stops |

#### What the application must accept

1. **Cold start.** The first visitor waits for Java and the database. Measured in a local container with 1 CPU and 1 GB: the
   backend is ready in **8 seconds**. Cloud Run and Neon add some seconds, to measure. A loading screen is displayed.
2. **One instance only.** The Socket.io rooms and the attempt limits (TB-24) are in memory. Two instances would not share
   them: set the maximum to 1. This also limits the bill. The attempt limits restart from zero at each stop.
3. **No background job while stopped.** The automatic cleanup of TB-16 would never run at a fixed hour. It must run at
   start (at most once per day), or be called by an external scheduler.
4. **Address of the players.** The attempt limits use the client address. Behind the proxy of the host, the trusted address
   must be set and tested again, else all the players share one limit (see [deployment.md](./deployment.md#reverse-proxy)).
5. **Portable container.** All these hosts run the same Docker image, so changing later costs little.

## 3. Comparison

| Criteria | A: VPS + compose | B: PaaS | C: free split | D: free frontend + billed by use |
|----------|------------------|---------|---------------|----------------------------------|
| Cost per month | €5 to €7, fixed | $5 to $13 | €0 to €5 | €0 for up to 50 h of play, then by use |
| Unexpected bill | No | Possible | Low | Possible: limit to 1 instance and set a budget alert |
| First visit after a pause | Immediate | Immediate on paid plans | Slow | **Slow: 8 s measured locally, up to 30 s expected** |
| Changes to the project | HTTPS (Caddy) | One config per platform | Backend URL, CORS | Backend URL, one port, socket only when playing, waiting message |
| Work to run it | Updates, backups, firewall | Low | Low, 3 providers | Low, 2 providers (Google, Neon) |
| WebSockets / Socket.io | Yes | Fly.io, Railway: yes. Others: one port | Depends on the backend host | Yes, connected again every 60 min at most |
| Data in the EU | Yes | Yes (EU regions) | Yes (EU regions) | Yes (choose Belgium or Frankfurt) |

## 4. Recommendation

For a cost that follows the use: **option D with Firebase Hosting, Google Cloud Run (`europe-west1`, 0 to 1 instance) and
Neon**. It costs **€0** while there is a player less than about 50 hours per month, plus the domain name. Firebase and Cloud
Run share one Google account.

- **Move to Fly.io** if the use stays above about 60 hours per month. Test first that a game is not cut by `autostop`, or
  leave the machine always on (about $8).
- **Choose option A** if the slow first visit is not acceptable: it is the simplest one, always on, with a fixed price.

Before opening to the public, measure on a test deployment: the cold start, the billed hours with one player, and the
client address in the logs.

### Proposed next user stories

| Story | Content | Points | Needed for |
|-------|---------|--------|------------|
| ~~Single origin~~ | Done on 2026-12-23. | 3 | All |
| ~~Production settings~~ | Done on 2026-12-23: safe by default, `dev` profile. | 2 | All |
| ~~Backend address~~ (done, TB-26) | `VITE_BACKEND_URL` when the frontend is built. Empty (default) = same address as the site. CORS already accepts another site. | 2 | C, D |
| ~~One port for the backend~~ (done, TB-26) | nginx in front of the ports 8081 and 9092, next to the backend or in the same image. | 3 | D, most of B |
| ~~Socket only when playing~~ (done, TB-26) | Open the socket on the play page only, close it when the tab is hidden for some minutes, then connect and refresh again. | 3 | D (useful for all) |
| ~~Waiting message~~ (done, TB-26) | "The server is starting" when the first answer is slow, with a new try. | 2 | D |
| ~~Sleeping database~~ (done, TB-26) | HikariCP settings for a database that cuts the connections; tested with Neon. | 2 | C, D |
| Deploy on Firebase and Cloud Run (files ready, TB-26) | `firebase.json`, Cloud Run settings (1 instance at most, 60 min timeout, trusted proxy), secrets, budget alert, guide in `deployment.md`. | 5 | D |
| ~~Backups~~ (files ready, TB-26) | Daily `pg_dump` kept 7 days, restore procedure. Neon free only keeps 6 hours of history. | 2 | All |
| HTTPS with Caddy | Caddy service in a `docker-compose.prod.yml`, domain in `.env`. | 2 | A |
| Server setup guide | Create the VPS, firewall, Docker, first deploy, update. | 2 | A |

The first deployment is still to do for option D.

## 5. Not verified

Fly.io free plan terms and IPv4 price, Koyeb sign-ups, Northflank multiple ports, Oracle free limits, OVH euro price,
Hetzner prices after October 2026, Railway several HTTP ports per service, Vercel and Netlify bandwidth, DigitalOcean
2 GB price.

For the update of 2026-12-23, only the price pages of Cloud Run and Cloud SQL were read directly. The other sites could not
be opened from the work environment: their figures come from search results that quote them, and Railway figures from
third-party sites (**3P**). Check again before choosing:

- Cloud Run: which of the two prices applies with open WebSockets, and the prices of `europe-west1`.
- Firebase: 10 GB per month in the documentation, but 360 MB per day on a price page; custom domain and HTTPS.
- Fly.io: free plan, and what `autostop` does during a game with only one machine.
- Scaleway: how long a WebSocket can stay open, and the number of ports.
- Neon: free storage (1 GB or 0.5 GB), and whether idle connections of the pool prevent the sleep.

## Sources

- Hetzner price changes: https://docs.hetzner.com/general/infrastructure-and-availability/price-adjustment/
- OVHcloud VPS: https://www.ovhcloud.com/en/vps/
- Scaleway instances: https://www.scaleway.com/en/pricing/virtual-instances/
- Oracle Always Free: https://docs.oracle.com/iaas/Content/FreeTier/resourceref.htm
- DigitalOcean droplets: https://www.digitalocean.com/pricing/droplets
- Fly.io pricing: https://fly.io/pricing-update/, managed Postgres: https://fly.io/docs/mpg
- Railway plans: https://docs.railway.com/pricing/plans, free plan: https://docs.railway.com/pricing/free-plan
- Render: https://render.com/pricing, https://render.com/docs/free, one port: https://render.com/docs/web-services
- Heroku: https://www.heroku.com/pricing
- Northflank: https://northflank.com/pricing
- Koyeb: https://www.koyeb.com/blog/koyeb-is-joining-mistral-ai-to-build-the-future-of-ai-infrastructure
- Cloud Run: https://cloud.google.com/run/pricing, WebSockets: https://docs.cloud.google.com/run/docs/triggering/websockets
- Cloudflare proxied ports: https://developers.cloudflare.com/fundamentals/reference/network-ports/
- Cloudflare Pages limits: https://developers.cloudflare.com/pages/platform/limits
- Neon: https://neon.com/pricing
- Supabase pausing: https://supabase.com/docs/guides/platform/free-project-pausing
- Aiven free tier: https://aiven.io/docs/products/postgresql/concepts/pg-free-tier
- GitHub Pages limits: https://docs.github.com/en/pages/getting-started-with-github-pages/github-pages-limits

Added on 2026-12-23:

- Cloud Run timeout: https://docs.cloud.google.com/run/docs/configuring/request-timeout, several containers:
  https://docs.cloud.google.com/run/docs/configuring/services/containers
- Cloud SQL: https://cloud.google.com/sql/pricing
- Firebase Hosting: https://firebase.google.com/docs/hosting/usage-quotas-pricing, limit of 60 seconds:
  https://firebase.google.com/docs/hosting/serverless-overview
- Fly.io machines: https://fly.io/docs/about/pricing/, WebSockets: https://docs.fly.io/networking/websockets
- Scaleway Containers: https://www.scaleway.com/en/docs/serverless-containers/reference-content/containers-limitations/,
  prices: https://www.scaleway.com/en/blog/navigating-the-hardware-supercycle-and-impact-on-scaleway-pricing/
- Railway sleep: https://docs.railway.com/deployments/serverless
- Neon free plan: https://neon.com/faqs/managed-postgres-databases-free-tier, sleep:
  https://neon.com/docs/guides/scale-to-zero-guide
