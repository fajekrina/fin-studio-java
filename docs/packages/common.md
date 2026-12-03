# Paket `common`

Kode bersama yang dipakai semua fitur. Padanan `common` dan `bootstrap` di fin-studio Python.

| Subpaket | Isi |
|---|---|
| `config` | `FinStudioProperties` (semua `fin-studio.*` sebagai record immutable), `WebConfig` (CORS), `ListValueParser` (nilai list dalam format JSON array atau dipisah koma, seperti pydantic-settings) |
| `error` | Format error setara FastAPI (lihat di bawah) |
| `id` | `UlidGenerator`: ULID 26 karakter untuk semua ID (`user_id`, `widget_id`, `message_id`, ...) |
| `mention` | `MentionParser`: mencari `@kode` di pesan chat |
| `persistence` | `AssignedIdEntity`: basis entity dengan ID dari aplikasi |
| `web` | `PingController` (`GET /ping`), `CurrentUser`, `ApiKeyAuthenticator` |

## Format error

Format default Spring (`timestamp`, `path`, ...) **tidak pernah** muncul. Semua error memakai bentuk yang sama dengan FastAPI:

| Kasus | Status | Body |
|---|---|---|
| Resource tidak ada, method salah, media type salah | 404 / 405 / 415 | `{"detail": "Not Found"}` |
| Validasi body/parameter gagal | 422 | `{"detail": [{"loc": ["body", "content"], "msg": "...", "type": "..."}]}`. `type`: `missing` (field tidak ada / null), `string_too_short` (field teks wajib berisi `""`, msg `String should have at least 1 character`), selain itu `value_error` |
| `ApplicationException` | 500 | `{"error": {"message": "...", "code": "..."}}` |
| Exception lain | 500 | `{"error": "Internal server error"}` |

`GlobalExceptionHandler` menangani error dari controller. `FastApiStyleErrorController` menggantikan `BasicErrorController` untuk error yang terjadi di luar controller.

Pada stream SSE, error dikirim sebagai event `{"error": "...", "type": "ValueError"}`. Nama `type` mengikuti nama tipe Python untuk error yang dikenal (`TypedException`), selain itu nama class Java.

## Mention `@kode`

- Pola: `@([a-z_][a-z0-9_]*)`, dicari pada teks yang sudah diubah ke huruf kecil; hasilnya unik sesuai urutan kemunculan.
- `highlightMentions` mengubah `@kode` menjadi `**@kode**`.
- Dipakai `ChatService` untuk mengambil konteks data point dan oleh `POST /api/chat/parse-mentions`.

## ID dan entity

Semua ID ditentukan aplikasi (ULID atau kode data point), bukan oleh database. `AssignedIdEntity` memberi tahu Spring Data bahwa entity baru harus di-`INSERT`. Tanpa itu, Spring Data akan memakai `merge`, sehingga ID duplikat diam-diam menjadi update.

## User saat ini

Belum ada autentikasi user. `CurrentUser.id()` selalu mengembalikan `fin-studio.mock-user-id` (`01ARZ3NDEKTSV4RRFFQ69G5FAV`), sama dengan `get_current_user_id()` di Python. Seed profil `local` membuat user ini. Saat autentikasi ditambahkan, hanya kelas ini yang perlu diganti.

API key: lihat [Autentikasi API key](../api-key-authentication.md).
