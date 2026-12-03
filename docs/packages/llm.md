# Paket `llm`

Integrasi dengan penyedia LLM. Padanan `domains/llm` dan `gateways/llm` di fin-studio Python.

| Layer | Kelas | Fungsi |
|---|---|---|
| `port` | `LlmClient`, `LlmMessage`, `LlmCallContext`, `ProcessingListener` | Kontrak yang dipakai service; tidak bergantung pada provider |
| `application` | `LlmService`, `LlmResponseParser` | Menyusun prompt, memanggil client, mengurai jawaban |
| `infrastructure` | `OpenAiCompatibleClient`, `GeminiAgentClient`, `GeminiAgentSseClient`, `StubLlmClient`, `LlmClientConfiguration` | Client HTTP per provider |
| `web` | `GenerateController` | `POST /api/generate` |

## Provider

Dipilih sekali saat start lewat `LLM_PROVIDER`:

| `LLM_PROVIDER` | Client | Endpoint | Catatan |
|---|---|---|---|
| `groq` (default) | `OpenAiCompatibleClient` | `GROQ__BASE_URL` + `/chat/completions` | Retry 2x untuk error koneksi/timeout/408/409/429/5xx |
| `openrouter` | `OpenAiCompatibleClient` | `OPENROUTER__BASE_URL` + `/chat/completions` | Sama dengan Groq |
| `gemini` | `GeminiAgentSseClient` (`GEMINI__USE_SSE=true`) atau `GeminiAgentClient` | Agent ADK: `POST /run_sse` atau `POST /run` | Butuh `GEMINI__BASE_URL`; aplikasi gagal start jika kosong |
| `stub` | `StubLlmClient` | — | Offline, tidak ada request keluar. Default profil `local`. Jawaban tetap: `content` = `[stub] <pesan>`, HTML contoh dengan `{{ nama }}`/`{{ segmen }}`, kartu contoh, dan `query` Oracle `SELECT … FROM data_points … FETCH FIRST 10 ROWS ONLY` yang bisa dijalankan SQL preview lokal |

Konfigurasi lengkap: [Konfigurasi](../configuration.md#llm).

### Gemini agent
- Setiap widget menyimpan `gemini_session_id`. Session dicek sebelum dipakai, dan dibuat ulang bila sudah tidak valid.
- REST: timeout di-retry 2x (jeda 2 s lalu 4 s) dengan session baru. Error lain dikembalikan sebagai jawaban `{"content": "<pesan error>"}`, bukan exception.
- SSE: setiap `functionCall`/`functionResponse` dari agent diteruskan ke frontend sebagai event `processing`. Hasil akhir diambil dari chunk terakhir. Jika stream diam lebih lama dari `GEMINI__API_TIMEOUT`, stream ditutup (`IdleWatchdog`).

## Prompt dan jawaban

- System prompt ada di `src/main/resources/prompts/`:
  - `widget-system.txt` untuk membuat widget;
  - `conversation-system.txt` untuk percakapan biasa.
  
  Keduanya identik byte-per-byte dengan prompt fin-studio Python dan dijaga test checksum.
- Pesan yang mengandung kata kunci HTML/widget memakai prompt widget; selain itu prompt percakapan.
- Dialek SQL: dengan `LLM_SQL_DIALECT=oracle`, prompt widget ditambah `sql-dialect-oracle.txt` (pakai `FETCH FIRST`, `UPPER() LIKE`, `CAST`, `SYSTIMESTAMP`, tanpa titik koma). File prompt asli tidak diubah, sehingga checksum tetap sama. Agent Gemini hanya menerima pesan terakhir (tanpa system prompt), jadi dialek SQL-nya diatur oleh agent itu sendiri.
- `max_tokens` dan `temperature` diambil dari konfigurasi `GROQ__*` untuk semua provider.
- LLM diharapkan menjawab JSON `{content, html, card, query}`. `LlmResponseParser`:
  - membuang blok kode markdown (```` ```json ````);
  - jika jawaban bukan JSON object, seluruh teks dipakai sebagai `content`;
  - `card` harus object (string JSON dicoba di-parse), selain itu `null`;
  - `html`/`query` yang bukan string menjadi `null`.

## Observability
Setiap panggilan dicatat sebagai observation `finstudio.llm.complete` dengan atribut provider dan mode. Isi prompt **tidak** pernah dicatat.
