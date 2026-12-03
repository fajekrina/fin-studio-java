# Testing

## Perintah

| Perintah | Isi | Butuh |
|---|---|---|
| `.\gradlew.bat test` | Unit, arsitektur (ArchUnit), slice web, API (MockMvc), persistence, client LLM (WireMock) | Oracle user `finstudio_test` |
| `.\gradlew.bat check` | `test` + gate coverage baris ≥ 80% untuk paket `common.*` dan `*.application` | Sama |
| `./gradlew postgresTest` | Test bertag `postgres`: Flyway PostgreSQL, JSON/JSONB, index unik kartu aktif | PostgreSQL (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`) |
| `./gradlew parityTest -Dparity.baseUrl=…` | Test bertag `parity`: replay `parity-fixtures/` ke service yang berjalan | Service + fixture rekaman |
| `k6 run tools/loadtest/k6-fin-studio.js` | Load test listing, preview, 20 stream SSE | Service berjalan |
| `.\gradlew.bat oracleMigrate --args="..."` | Alat salin/verifikasi data PostgreSQL → Oracle (bukan test; lihat `tools/oracle-migrate/README.md`) | Kedua database |

Laporan: `build/reports/tests/test/index.html`, coverage di `build/reports/jacoco/test/html/index.html`.

**Tidak ada test yang memanggil LLM sungguhan.** Client LLM diarahkan ke WireMock, dan profil `local` memakai provider `stub`.

## Profil `test`

`src/test/resources/application-test.yml`:
- database Oracle `TEST_DB_URL`/`TEST_DB_USERNAME`/`TEST_DB_PASSWORD` (default `finstudio_test@localhost:1521/freepdb1`, password dari `.env`);
- port management mati, tracing mati, SQL preview mati (kecuali diaktifkan per test).

Data Oracle bersifat permanen, jadi `TestSchemaReset` menjalankan `flyway.clean()` lalu `migrate()` setiap kali context `@SpringBootTest` dibuat. Sebagai pengaman, clean **ditolak** bila username DB tidak berakhiran `_TEST`, supaya salah konfigurasi tidak pernah menghapus schema aplikasi. Test `@DataJpaTest` cukup mengandalkan rollback transaksi.

## Kelompok test

| Paket / kelas | Isi |
|---|---|
| `ArchitectureTest` | Aturan layer (lihat [Arsitektur](architecture.md#aturan-dependensi)) |
| `api.*` | Endpoint lewat MockMvc + database test: users, data points, widgets, chat REST, chat SSE (Gemini via WireMock), preview, SQL preview |
| `persistence.PersistenceMappingTest` | Entity vs skema (`validate`), round-trip JSON, CLOB > 32 KB, index unik kartu aktif, string kosong di Oracle |
| `persistence.PostgresPersistenceMappingTest`, `PostgresSmokeTest` | Sama untuk PostgreSQL (tag `postgres`) |
| `llm.infrastructure.LlmClientsTest` | Groq/OpenRouter/Gemini REST & SSE: retry, timeout, bentuk error |
| `unit.*` | Logika teks (mention, parser jawaban LLM, konversi query string, ...) dan cabang yang sulit dicapai lewat API |
| `tools.oraclemigrate.*` | Alat salin data: konversi `rules_sql`, normalisasi nilai untuk checksum, parsing `.env`, argumen CLI |
| `common.*` | Format error, parser konfigurasi, API key |
| `parity.ParityReplayTest` | Replay fixture (tag `parity`) |

## Parity dengan fin-studio Python

`parity-fixtures/` berisi pasangan request/response yang direkam dari service Python. `parityTest` mengirim request yang sama ke service Java dan membandingkan responsnya. Cara merekam dan aturan perbandingan: [parity-fixtures/README.md](../parity-fixtures/README.md).

## CI (`.gitlab-ci.yml`)

| Job | Stage | Isi |
|---|---|---|
| `compile` | build | `./gradlew assemble` |
| `unit` | test | `./gradlew check` dengan service Oracle Free (`$ORACLE_IMAGE`) |
| `postgres-it` | test | `./gradlew postgresTest` dengan service PostgreSQL |
| `schema-equivalence` | test | Skema dari migrasi Alembic repo Python == `postgresql/V1__baseline.sql` (hanya bila `PYTHON_REPO_URL` di-set) |
| SAST, Secret Detection | test | Template GitLab |
| `image` | package | Build image (Kaniko), hanya di branch default |
| `image-smoke` | package | Jalankan image + Oracle, tunggu `GET /ping` sukses |

Service Oracle di CI butuh runner dengan RAM ≥ 2 GB. Hikari menunggu sampai 180 s sementara Oracle start.
