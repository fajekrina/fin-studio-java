# Dockerfile & deploy

## Image

`Dockerfile` multistage:

| Stage | Base | Isi |
|---|---|---|
| `build` | `eclipse-temurin:21-jdk` | Unduh dependency (layer cache), `bootJar` tanpa test, ekstrak JAR per layer (`-Djarmode=tools`) |
| `runtime` | `eclipse-temurin:21-jre` | Layer dependency → loader → snapshot → aplikasi; user non-root `app` (UID/GID 2000) |

- Zona waktu dipaku: `TZ=UTC`, `-Duser.timezone=UTC`.
- Heap mengikuti batas container: `-XX:MaxRAMPercentage=75`.
- Port: `8000` (aplikasi), `8081` (actuator).
- Driver Oracle ikut di dalam JAR, jadi image tidak butuh Oracle Instant Client.

```bash
docker build -t fin-studio-service .
docker run --rm -p 8000:8000 -p 8081:8081 \
  -e DB_URL=jdbc:oracle:thin:@//<host>:1521/<service> -e DB_USERNAME=... -e DB_PASSWORD=... \
  -e LLM_PROVIDER=groq -e GROQ__API_KEY=... \
  fin-studio-service
```

## `compose.yaml`

Untuk menjalankan semuanya dengan Docker:

| Service | Image | Port |
|---|---|---|
| `oracle` | `gvenzl/oracle-free:23-slim-faststart` (user `finstudio` dibuat otomatis di `FREEPDB1`) | `1521` |
| `app` | Dibangun dari `Dockerfile`; membaca `.env` bila ada | `8000`, `8081` |
| `jaeger` | `jaegertracing/all-in-one` (UI trace) | `16686`, `4317`, `4318` |

```bash
docker compose up --build
# http://localhost:8000/ping
# http://localhost:16686   (Jaeger UI)
```

Password di `compose.yaml` hanya untuk container lokal sekali pakai.

## Deploy ke server

Checklist:
- [ ] `DB_URL`/`DB_USERNAME`/`DB_PASSWORD` dan secret LLM dari secret store, **bukan** di image.
- [ ] `SQL_PREVIEW_DB_URL` mengarah ke user read-only yang hanya boleh `SELECT` tabel yang disetujui.
- [ ] `DB_TIME_ZONE` sama dengan zona waktu sesi database.
- [ ] `SPRING_PROFILES_ACTIVE=staging` atau `production` (log JSON).
- [ ] Probe orchestrator: liveness `GET :8081/actuator/health/liveness`, readiness `GET :8081/actuator/health/readiness`.
- [ ] Reverse proxy tidak mem-buffer `text/event-stream` (`proxy_buffering off`), timeout baca ≥ 960 s.
- [ ] Service tidak terekspos ke internet tanpa gateway yang melakukan autentikasi (lihat [Autentikasi API key](api-key-authentication.md)).
- [ ] Alert untuk 5xx, p95 latency, pool Hikari (`hikaricp_connections_active`), dan durasi `finstudio.llm.complete`.

Shutdown berjalan graceful: request yang sedang berjalan diselesaikan dulu sebelum aplikasi berhenti.
