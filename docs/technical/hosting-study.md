# Study: put Twobingo online at minimal cost

- **Date**: 2026-12-21
- **Goal**: find the cheapest way to run Twobingo on the internet for a small audience (tens of players), with HTTPS.
- **Status**: proposal, waiting for a decision (see [decisions-2026-12-21.md](../specifications/decisions/decisions-2026-12-21.md)).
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

The frontend also has `http://localhost:8081` and `http://localhost:9092` written in its code
(`services/api.js`, `services/notificationCenter.js`). This does not work online at all.

**So, whatever the host, one change is needed first**: make the frontend call relative URLs (`/api/...` and
`/socket.io/`), and let the web server (nginx, or Caddy) forward them to the backend:

```
browser ──https──> Caddy or nginx (port 443)
                     ├── /            -> frontend static files
                     ├── /api/        -> backend:8081
                     └── /socket.io/  -> backend:9092 (WebSocket upgrade)
```

Benefits: one origin (no CORS needed), one port, one HTTPS certificate, the backend ports stay private. This is
the answer to decision 2026-12-20 #2 / 2026-12-21 #1. Estimated size: about 3 story points (2 frontend URLs, the
nginx config, the docs, tests).

## 2. Options

### Option A: one small VPS with the existing `docker compose` (recommended)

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

## 3. Comparison

| Criteria | A: VPS + compose | B: PaaS | C: free split |
|----------|------------------|---------|---------------|
| Cost per month | €5 to €7 | $5 to $13 | €0 to €5 |
| Reliability (no sleep, no expiry) | Good | Good on paid plans | Weak (sleep, limits change) |
| Changes to the project | Relative URLs + Caddy | Relative URLs + one config per platform | Relative URLs, frontend build URL, CORS |
| Work to run it | Updates, backups, firewall | Low | Low, but 3 providers |
| WebSockets / Socket.io | Yes | Fly.io, Railway: yes. Render, Heroku, Cloud Run: needs the single-port change | Depends on the backend host |
| Data in the EU | Yes | Yes (EU regions) | Yes (EU regions) |

## 4. Recommendation

1. **Option A**: one **Hetzner CAX11** (or OVH VPS-1) with the existing `docker compose`, **Caddy** in front for
   HTTPS, and a daily `pg_dump` backup. About **€6 to €7 per month** + the domain.
2. Before that, do the **single-origin change** (relative URLs, `/api` and `/socket.io/` forwarded by the web
   server). It is needed for every option, and it also removes the backend ports from the host.
3. If even €6 is too much: option C with Neon + Cloudflare Pages + Fly.io, accepting the limits of free tiers.

### Proposed next user stories (if option A is chosen)

| Story | Content | Points |
|-------|---------|--------|
| Single origin | Frontend uses relative URLs; nginx forwards `/api` and `/socket.io/`; backend ports not published. | 3 |
| HTTPS with Caddy | Caddy service in a `docker-compose.prod.yml`, domain in `.env`, automatic certificates. | 2 |
| Production profile | `application-prod.properties` with the safe settings now set in `docker-compose.yml` (decision 2026-12-20 #3). | 2 |
| Backups | Daily `pg_dump` of the database, kept 7 days, restore procedure in `deployment.md`. | 2 |
| Server setup guide | Step by step in `deployment.md`: create the VPS, firewall (22, 80, 443 only), install Docker, first deploy, update. | 2 |

## 5. Not verified

Fly.io free plan terms and IPv4 price, Koyeb sign-ups, Northflank multiple ports, Oracle free limits, OVH euro price,
Hetzner prices after October 2026, Railway several HTTP ports per service, Vercel and Netlify bandwidth, DigitalOcean
2 GB price.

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
