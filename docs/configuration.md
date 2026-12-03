# Konfigurasi

Semua nilai dibaca dari environment variable. Nama env var sama dengan fin-studio Python, termasuk pemisah `__` untuk konfigurasi bertingkat (`GROQ__API_KEY`). Profil `local` dan `test` juga membaca file `.env` di root project (format `KEY=value`, di-ignore git; contoh di `.env.example`).

## Profil Spring

| Profil | Dipakai untuk | Database | LLM default |
|---|---|---|---|
| (default) | Server, CI | `DB_URL` | `groq` |
| `local` | Development | Oracle lokal `finstudio@localhost:1521/freepdb1` + seed | `stub` (offline) |
| `test` | `./gradlew test` | Oracle `finstudio_test` (schema dihapus tiap run) | WireMock (di test) |
| `staging`, `production` | Server | `DB_URL` | `groq` | 

Profil `staging`/`production` menulis log dalam format JSON (ECS).

```powershell
.\gradlew.bat bootRun --args='--spring.profiles.active=local'
java -jar build/libs/fin-studio-service.jar --spring.profiles.active=production
```

## Aplikasi

| Env var | Default | Fungsi |
|---|---|---|
| `APP_NAME` | `bootstrap` | Nama aplikasi (juga `service.name` di trace) |
| `ENVIRONMENT` | `local` | `local`, `test`, `staging`, `production` |
| `DEBUG` | `false` | Mode debug |
| `PORT` | `8000` | Port HTTP aplikasi |
| `MANAGEMENT_PORT` | `8081` (`local`: `8091`) | Port actuator (health) |
| `LOG_LEVEL` | `INFO` (`local`: `DEBUG`) | Level log paket `id.co.bni.finstudio` |
| `API_KEY` | kosong | Lihat [Autentikasi API key](api-key-authentication.md) |
| `CORS_ORIGINS` | kosong (`local`: `*`) | JSON array (`["https://a","https://b"]`) atau dipisah koma |
| `CORS_METHODS`, `CORS_HEADERS` | `*` | Sama formatnya dengan `CORS_ORIGINS` |

## Database

| Env var | Default | Fungsi |
|---|---|---|
| `DB_URL` | kosong (`local`: `jdbc:oracle:thin:@//localhost:1521/freepdb1`) | JDBC URL. Oracle: `jdbc:oracle:thin:@//<host>:1521/<service>`; PostgreSQL: `jdbc:postgresql://<host>:5432/<db>` |
| `DB_USERNAME`, `DB_PASSWORD` | kosong (`local`: `finstudio`) | Kredensial |
| `DB_TIME_ZONE` | `UTC` | Zona waktu untuk timestamp yang diisi aplikasi (`chat_messages.created_at`); samakan dengan zona waktu sesi database |
| `TEST_DB_URL`, `TEST_DB_USERNAME`, `TEST_DB_PASSWORD` | `localhost:1521/freepdb1`, `finstudio_test` | Hanya profil `test`. Username **harus** berakhiran `_TEST` |

Pool koneksi: maksimal 30 koneksi, umur koneksi maksimal 1 jam.

## SQL preview

| Env var | Default | Fungsi |
|---|---|---|
| `SQL_PREVIEW_ENABLED` | `true` | Mematikan endpoint SQL preview |
| `SQL_PREVIEW_DB_URL`, `SQL_PREVIEW_DB_USERNAME`, `SQL_PREVIEW_DB_PASSWORD` | kosong (`local`: `finstudio_ro`) | Koneksi read-only terpisah. Kosong = datasource utama (tidak disarankan di produksi) |
| `SQL_PREVIEW_DB_SCHEMA` | kosong (`local`: `FINSTUDIO`) | Schema pemilik tabel untuk user read-only |
| `SQL_PREVIEW_QUERY_TIMEOUT` | `5s` | Batas waktu query |
| `SQL_PREVIEW_MAX_ROWS` | `1000` | Batas jumlah baris |

## LLM

| Env var | Default | Fungsi |
|---|---|---|
| `LLM_PROVIDER` | `groq` (`local`: `stub`) | `groq`, `openrouter`, `gemini`, `stub` |
| `LLM_SQL_DIALECT` | `postgresql` (`local`: `oracle`) | Dialek SQL yang diminta dari LLM untuk `query`/`rules_sql`. `postgresql` = prompt asli tanpa tambahan; `oracle` = prompt widget ditambah `prompts/sql-dialect-oracle.txt`. Samakan dengan database yang menjalankan SQL preview. Hanya berlaku untuk `groq`/`openrouter` (agent Gemini tidak menerima system prompt) |
| `GROQ__API_KEY` | — | API key Groq |
| `GROQ__MODEL` | `moonshotai/kimi-k2-instruct-0905` | Model |
| `GROQ__BASE_URL` | `https://api.groq.com/openai/v1` | |
| `GROQ__TIMEOUT` | `60s` | |
| `GROQ__MAX_TOKENS_HTML` | `4096` | Max token saat membuat widget (dipakai semua provider) |
| `GROQ__MAX_TOKENS_CONVERSATION` | `1024` | Max token percakapan (dipakai semua provider) |
| `GROQ__TEMPERATURE` | `0.7` | Dipakai semua provider |
| `OPENROUTER__API_KEY` | — | |
| `OPENROUTER__MODEL` | `moonshotai/kimi-k2-0905` | |
| `OPENROUTER__BASE_URL` | `https://openrouter.ai/api/v1` | |
| `OPENROUTER__TIMEOUT` | `600s` | |
| `GEMINI__BASE_URL` | — | URL agent ADK. **Wajib** bila `LLM_PROVIDER=gemini` |
| `GEMINI__APP_NAME` | `analytic_agent` | Nama app ADK |
| `GEMINI__USER_ID` | `apri` | User ADK |
| `GEMINI__SESSION_TIMEOUT` | `30` (detik) | Timeout cek/buat session |
| `GEMINI__API_TIMEOUT` | `900` (detik) | Timeout panggilan agent / jeda antar-chunk SSE |
| `GEMINI__USE_SSE` | `true` | `true` = `/run_sse`, `false` = `/run` |

Request HTTP async (SSE) dibatasi 960 s, yaitu `GEMINI__API_TIMEOUT` + 60 s.

## Observability

| Env var | Default | Fungsi |
|---|---|---|
| `OTEL_EXPORTER_OTLP_ENDPOINT` | — | Endpoint OTLP. Tanpa ini trace/log tidak diekspor |
| `OTEL_TRACES_SAMPLING` | `1.0` (`local`: `0`) | Rasio sampling trace |
| `OTEL_METRICS_EXPORT_ENABLED` | `false` | Ekspor metrics lewat OTLP |

## Tidak dipakai

`DRAMATIQ__REDIS_URL` dari versi Python tidak dipakai: tidak ada antrean pesan (lihat [ADR 0003](adr/0003-chat-persisted-synchronously.md)).
