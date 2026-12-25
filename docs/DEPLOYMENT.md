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
