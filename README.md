# fin-studio-service

Backend **Web Builder Platform** fin-studio: Java 21 + Spring Boot 4.1, database Oracle. Implementasi Java dari API fin-studio Python (FastAPI) dengan kontrak HTTP yang sama: path, body JSON (snake_case), format SSE, dan format error.

Pengguna membuat **widget** (HTML + kartu JSON + aturan SQL) lewat chat dengan LLM. Data yang tersedia disebut di chat dengan `@kode` data point. Hasilnya disimpan sebagai versi widget dan bisa di-preview dengan data nasabah dummy.
 
## Fitur

| Area | Endpoint | Keterangan |
|---|---|---|
| Users | `/api/users/**` | Registrasi (bcrypt), profil |
| Data points | `/api/data-points/**` | Katalog data point + referensi API/HTML, konteks untuk LLM |
| Widgets | `/api/widgets/**` | CRUD, arsip, soft delete, versi, kartu JSON |
| Chat | `/api/chat/**`, `/api/chat-sse/**` | Chat REST dan streaming SSE, mention `@kode`, riwayat |
| Preview | `/widgets/{id}/preview`, `/widgets/{id}/sql/preview` | Render template Jinja, SQL preview read-only |
| LLM | `/api/generate` | Groq, OpenRouter, Gemini agent (REST/SSE), stub offline |
| Ops | `/ping`, `/actuator/health/**` | Health, liveness, readiness; trace & log OpenTelemetry |

Detail: [docs/api-documentation.md](docs/api-documentation.md).

## Mulai cepat

### Prasyarat
- **JDK 21** (mis. Eclipse Temurin).
- **Oracle 23ai/26ai**: Oracle AI Database Free terpasang lokal, atau lewat Docker (`docker compose up oracle`). Oracle Instant Client tidak diperlukan.
- Tidak butuh Redis atau message broker.

### 1. Siapkan database (sekali)
```powershell
# Butuh password SYS; tiga password user diminta interaktif dan tidak disimpan di file.
sqlplus sys@//localhost:1521/freepdb1 as sysdba "@tools/oracle/create-users.sql"
copy .env.example .env          # isi DB_PASSWORD, TEST_DB_PASSWORD, SQL_PREVIEW_DB_PASSWORD
```

### 2. Jalankan
```powershell
.\gradlew.bat bootRun --args="--spring.profiles.active=local"
```
Dari IntelliJ: pilih run configuration **FinStudioApplication (local)** (`.run/`). Tanpa profil `local`, aplikasi gagal start dengan `Failed to configure a DataSource: 'url' attribute is not specified`.

- `http://localhost:8000/ping` → `{"ping":"pong!"}`
- `http://localhost:8091/actuator/health`

Profil `local`: Oracle lokal (user `finstudio`) dengan seed mock user dan 2 data point, LLM `stub` (offline), tracing mati. Flyway membuat tabel saat start pertama.

### 3. Aktifkan SQL preview (sekali, setelah start pertama)
```powershell
sqlplus finstudio@//localhost:1521/freepdb1 "@tools/oracle/grant-readonly.sql"
```

### 4. Test
```powershell
.\gradlew.bat check     # test + gate coverage; memakai user finstudio_test (schema-nya dihapus tiap run)
```

Untuk memakai LLM sungguhan, set `LLM_PROVIDER=groq|openrouter|gemini` beserta key/URL-nya di `.env` (lihat [docs/configuration.md](docs/configuration.md#llm)).

## Dokumentasi

| Halaman | Isi |
|---|---|
| [docs/index.md](docs/index.md) | Gambaran umum dan daftar isi |
| [docs/architecture.md](docs/architecture.md) | Paket, layer, aturan dependensi, transaksi |
| [docs/packages/](docs/packages/common.md) | `common`, domain, `llm`, `preview` |
| [docs/database.md](docs/database.md) | Skema, Flyway, Oracle lokal, perilaku khas Oracle |
| [docs/api-documentation.md](docs/api-documentation.md) | Endpoint, SSE, contoh alur |
| [docs/api-key-authentication.md](docs/api-key-authentication.md) | API key |
| [docs/configuration.md](docs/configuration.md) | Profil dan environment variable |
| [docs/testing.md](docs/testing.md) | Test, parity, CI |
| [docs/dockerfile.md](docs/dockerfile.md) | Image, compose, checklist deploy |
| [docs/adr/summary.md](docs/adr/summary.md) | Keputusan arsitektur |

## Struktur

```text
src/main/java/id/co/bni/finstudio/
├── common/      config, error (format FastAPI), id (ULID), mention, persistence, web
├── user/        domain · application · web
├── datapoint/   domain · application · web
├── widget/      domain · application · web
├── carding/     domain
├── chat/        domain · application · web (REST + SSE)
├── llm/         port · application · infrastructure · web
└── preview/     render template (Jinjava), SQL preview, data dummy
src/main/resources/
├── application*.yml
├── db/migration/oracle/       Flyway Oracle
├── db/migration/postgresql/   Flyway PostgreSQL
├── db/seed-local/             seed profil local
└── prompts/                   system prompt LLM
src/test/                      test unit, API, persistence, parity
parity-fixtures/               fixture rekaman untuk parityTest
postman/                       koleksi Postman (41 request) + environment lokal
tools/                         oracle/ (skrip user DB), oracle-migrate/ (salin data PostgreSQL → Oracle), parity/, schema/, loadtest/ (k6)
docs/                          dokumentasi
```

## Postman

Import `postman/fin-studio.postman_collection.json` dan `postman/fin-studio-local.postman_environment.json`, pilih environment **fin-studio local**, lalu jalankan dengan *Collection Runner* secara berurutan. `userId`, `widgetId`, `versionId`, dan `messageId` disimpan otomatis ke collection variables.

`{{ nama }}` dan `{{ segmen }}` di body *Create version* adalah variabel template Jinja, bukan variabel Postman, dan dikirim apa adanya.
