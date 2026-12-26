# Production Deployment & Free Hosting Feasibility

## Containerised Production Stack

Use `docker-compose.prod.yml` with a host-local `.env.prod` copied from `.env.prod.example`:

- **postgres**: PostgreSQL 17 Alpine with persistent `pgdata` volume, internal network only, 1 GB memory limit.
- **llama-cpp**: `ghcr.io/ggml-org/llama.cpp:server` on internal network only (no published port), read-only model mount, 1.5 GB memory limit.
- **backend**: Multi-stage `eclipse-temurin:25-jdk` -> `25-jre` non-root container (`KRIKBUZZ_LOCAL_SHUTDOWN_ENABLED=false`), Flyway migrations on startup, 1 GB memory limit.
- **frontend**: Multi-stage Node 22 build -> `nginxinc/nginx-unprivileged:1.27-alpine` with security headers, `/api/` and WebSocket `/ws` reverse proxy, 256 MB memory limit.

Terminate HTTPS/WSS in front of `frontend` using Caddy or Certbot when a public domain is attached.

## Verified Free Hosting Comparison (INR 0 Budget, target through 31 Jan 2027)

| Provider | Compute / RAM | Database / Storage | Sleep / Expiry | Card / Account | Fit for Java 25 + PG17 + `llama.cpp` |
| --- | --- | --- | --- | --- | --- |
| **Oracle Cloud Always Free (Ampere A1)** | **2 OCPU / 12 GB RAM** ARM (1,500 OCPU hrs, 9,000 GB hrs/mo) | **200 GB** Block Volume; 10 TB egress/mo | No sleep; idle reclaim if CPU < 20% for 7 days | Verification card required (INR 0 charge); regional capacity limits | **BEST FIT** — runs full Docker Compose stack continuously |
| Render Free | 512 MB RAM, shared CPU | 256 MB RAM / 1 GB PG | **Sleeps after 15 min idle; free PG expires after 30 days** | Email / GitHub | Not suitable (insufficient RAM, 30-day DB expiry) |
| Neon Free | Serverless PG only | 1 GB/project | Scales to zero after 5 min idle | Email / GitHub | DB-only; no Java/`llama.cpp` compute |
| Supabase Free | Nano PG only (0.5 GB RAM) | 500 MB DB | Pauses after 7 days idle | Email / GitHub | DB-only; no Java/`llama.cpp` compute |
| Fly.io Free | $5/mo credit (card) / $1 trial | $0.15/GB volume | Usage-capped | Card required for $5/mo | Tight RAM for Java 25 + `llama.cpp` + PG17 together |
| Railway Free | $1–$5/mo credit | 0.5 GB volume | Sleeps on idle | Email / GitHub | Insufficient RAM/disk for continuous `llama.cpp` |

**Recommended host**: **Oracle Cloud Always Free Ampere A1 (2 OCPU / 12 GB RAM)** running `docker-compose.prod.yml`. Do not create accounts or activate billing without participant approval.

## Production Startup, HTTPS/WSS, Backup & Rollback

- **Startup**: Copy `.env.prod.example` to `.env.prod` (never commit `.env.prod`), set strong `DB_PASSWORD` and base64 32-byte `JWT_SECRET`, and run `docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build`.
- **HTTPS/WSS**: Place Caddy in front of `frontend` (`reverse_proxy frontend:8080`) for automatic TLS certificates and WebSocket upgrade support. Set `BIND_ADDR=127.0.0.1` when fronting with a host reverse proxy.
- **ARM64 (Oracle A1)**: `postgres:17-alpine`, `eclipse-temurin:25-{jdk,jre}`, `node:22-alpine`, `nginxinc/nginx-unprivileged:1.27-alpine`, and `ghcr.io/ggml-org/llama.cpp:server` publish `linux/arm64` manifests (runtime build verification pending ARM64 host / active Docker daemon).
- **Backup**: `docker compose -f docker-compose.prod.yml exec -T postgres pg_dump -U krikbuzz_app krikbuzz_live | gzip > backup.sql.gz`
- **Recovery / Rollback**: Restore via `gunzip -c backup.sql.gz | docker compose -f docker-compose.prod.yml exec -T postgres psql -U krikbuzz_app krikbuzz_live`. Roll back application containers by checking out the prior verified Git commit and running `up -d --build backend frontend`.

## GCE + Cloudflare Hosting Feasibility (26 December 2026)

- **Measured 6-Container Footprint** (`docker stats` on `krikbuzz-production-test`): `backend-1` `327.9 MiB`, `backend-2` `332.0 MiB`, `llama-cpp` `350.7 MiB`, `postgres` `54.8 MiB`, `redis` `32.8 MiB`, `frontend` `10.8 MiB` (**~1.08 GiB total active RAM**).
- **GCE Always Free (`e2-micro`, 1 GB RAM, 30 GB PD)**: Insufficient RAM for local `llama.cpp` + 2 backend replicas (and tight for single-replica + `llama.cpp` ~780 MiB).
- **GCE Free Trial (\$300 USD / 90 days)**: `e2-medium` (2 vCPU, 4 GB RAM, ~\$25/mo) or `e2-standard-2` (2 vCPU, 8 GB RAM, ~\$49/mo) + 30 GB PD easily runs the full 6-container stack through **31 January 2027** (36 days remaining) at INR 0 out-of-pocket, paired with **Cloudflare Free** DNS + Proxied TLS/WSS (native WebSockets supported on Free plan).
- **Status**: No billing activated, no cloud accounts created, and no public deployment performed.
