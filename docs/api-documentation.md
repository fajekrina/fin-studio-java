# Dokumentasi API

Base URL lokal: `http://localhost:8000`. Semua body JSON memakai **snake_case**. Kontrak sama dengan fin-studio Python, termasuk path dengan dan tanpa garis miring di akhir (`/api/widgets` dan `/api/widgets/`).

Koleksi Postman lengkap (41 request) ada di `postman/`. Import `fin-studio.postman_collection.json` dan `fin-studio-local.postman_environment.json`, lalu jalankan berurutan dengan *Collection Runner*.

## Ringkasan endpoint

### Health
| Method | Path | Respons |
|---|---|---|
| GET | `/ping` | `{"ping": "pong!"}` |
| GET | `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness` | Di port management (`8081`; profil local `8091`) |

### Users (`/api/users`)
| Method | Path | Body | Respons |
|---|---|---|---|
| POST | `/register` | `{email, name, password}` | 201 profil user; 400 `Email already registered` |
| GET | `/{user_id}` | — | Profil user; 404 `User not found` |

### Data points (`/api/data-points`)
| Method | Path | Body / query | Respons |
|---|---|---|---|
| POST | `/` | `{code, name, description?, category?}` | 201 data point |
| GET | `/` | `?category=&is_active=true` | Daftar data point |
| GET | `/{code}` | — | Data point; 404 `Data point not found` |
| POST | `/api-references` | `{data_point_code, name, uri, response_example, http_method?, request_example?, description?}` | 201 |
| GET | `/{code}/api-references` | `?is_active=true` | Daftar |
| POST | `/html-references` | `{data_point_code, name, html_content, css_content?, js_content?, description?, preview_image_url?}` | 201 |
| GET | `/{code}/html-references` | `?is_active=true` | Daftar |
| POST | `/context` | `["kode1", "kode2"]` | `{data_points, api_references, html_references}` |

### Widgets (`/api/widgets`)
| Method | Path | Body / query | Respons |
|---|---|---|---|
| GET | `/` | `?status_filter=&page=1&page_size=20` | `{items, total, page, page_size, total_pages}` |
| GET | `/{widget_id}` | — | Widget; 404 `Widget not found` |
| PATCH | `/{widget_id}` | `{name?, description?, status?}` | Widget |
| DELETE | `/{widget_id}` | — | Widget berstatus `deleted` (soft delete) |
| POST | `/{widget_id}/archive` | — | Widget berstatus `archived` |
| POST | `/{widget_id}/versions` | `{html_content, card_content?, rules_sql?, chat_message_id?, data_point_codes?, version_number?}` | 201 versi |
| GET | `/{widget_id}/versions` | — | Daftar versi |
| GET | `/{widget_id}/versions/{version_id}` | — | Versi; 404 `Version not found` |
| GET | `/{widget_id}/versions/{version_id}/data-points` | — | Daftar kode data point |

### Chat REST (`/api/chat`)
| Method | Path | Body / query | Respons |
|---|---|---|---|
| POST | `/widgets` | `{content}` | 201 `{content, html, card, query, widget_id, llm_provider}`; membuat widget baru |
| POST | `/widgets/{widget_id}/send` | `{content}` | 201, bentuk sama |
| GET | `/widgets/{widget_id}/history` | — | `{widget_id, messages: [...]}` |
| DELETE | `/widgets/{widget_id}/history` | — | 204 |
| GET | `/messages/{message_id}` | — | Pesan; 404 `Message not found` |
| POST | `/parse-mentions` | `?content=...` | `{original, highlighted, mentions, mentions_count}` |

### Chat SSE (`/api/chat-sse`)
| Method | Path | Body |
|---|---|---|
| POST | `/widgets` | `{content}` |
| POST | `/widgets/{widget_id}/send` | `{content}` |

### Preview
| Method | Path | Respons |
|---|---|---|
| GET | `/widgets/{widget_id}/preview` (atau `/api/...`) | `text/html`; query string menimpa data dummy |
| POST | `/widgets/{widget_id}/sql/preview` (atau `/api/...`) | `{success, rows, count, error}`, selalu 200 |

Detail: [Paket preview](packages/preview.md).

### LLM
| Method | Path | Body | Respons |
|---|---|---|---|
| POST | `/api/generate` | `{prompt}` | Jawaban LLM tanpa menyimpan apa pun |

## Format SSE

Header: `Content-Type: text/event-stream`, `Cache-Control: no-cache`, `X-Accel-Buffering: no`, status **201**. Setiap event berbentuk `data: <json>` diikuti baris kosong.

```text
data: {"type":"processing","content":"...memanggil tool","html":null,"query":null,"card":null,"processing":true,"processing_time":"1.2s"}

data: {"type":"response","content":"Widget siap","html":"<div>...</div>","card":{...},"query":"SELECT ...","widget_id":"01J...","llm_provider":"gemini","processing":false}

data: [DONE]
```

- `processing`: progres dari agent (hanya Gemini SSE), bisa muncul berkali-kali.
- `response`: hasil akhir, dikirim sekali.
- `[DONE]`: akhir stream.
- Bila gagal: satu event `{"error": "...", "type": "..."}` tanpa `[DONE]`.

Reverse proxy di depan service **tidak boleh** mem-buffer `text/event-stream` (mis. nginx `proxy_buffering off`), dan timeout bacanya minimal 960 s.

## Format error

Lihat [Paket common](packages/common.md#format-error).

## Contoh alur

```bash
# 1. Data point + referensi
curl -X POST localhost:8000/api/data-points/ -H 'Content-Type: application/json' \
  -d '{"code":"transaction_amount","name":"Transaction Amount","category":"financial"}'
curl -X POST localhost:8000/api/data-points/api-references -H 'Content-Type: application/json' \
  -d '{"data_point_code":"transaction_amount","name":"Get amount","uri":"/api/transactions/amount","response_example":"{\"amount\": 1000}"}'

# 2. Mulai chat (membuat widget baru), menyebut data point dengan @
curl -X POST localhost:8000/api/chat/widgets -H 'Content-Type: application/json' \
  -d '{"content":"Buat kartu total @transaction_amount 30 hari terakhir"}'
# -> {"content": "...", "html": "...", "card": {...}, "query": "...", "widget_id": "01J...", "llm_provider": "stub"}

# 3. Lanjutkan percakapan, versi streaming
curl -N -X POST localhost:8000/api/chat-sse/widgets/<widget_id>/send -H 'Content-Type: application/json' \
  -d '{"content":"Ganti warnanya menjadi biru"}'

# 4. Simpan hasil sebagai versi widget
curl -X POST localhost:8000/api/widgets/<widget_id>/versions -H 'Content-Type: application/json' \
  -d '{"html_content":"<div>{{ nama }}</div>","card_content":{"title":"Total"},"rules_sql":"SELECT 1 AS total","data_point_codes":["transaction_amount"]}'

# 5. Preview dan SQL preview
curl 'localhost:8000/widgets/<widget_id>/preview?nama=Budi'
curl -X POST localhost:8000/widgets/<widget_id>/sql/preview -H 'Content-Type: application/json' -d '{}'
```

Dengan profil `local`, provider LLM adalah `stub` (offline), jadi jawaban chat berupa teks contoh.
