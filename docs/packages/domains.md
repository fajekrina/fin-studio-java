# Paket domain

Setiap fitur berdiri sendiri dan punya layer `domain` (entity + repository), `application` (service + DTO), dan `web` (controller). Padanan `domains/*` di fin-studio Python.

## `user`

- Tabel `users`. Endpoint: `POST /api/users/register`, `GET /api/users/{user_id}`.
- Password disimpan sebagai hash bcrypt (`spring-security-crypto`). Hash `$2b$` buatan Python tetap bisa diverifikasi.
- Hash password tidak pernah dikembalikan di API.
- Email terdaftar → `400 {"detail": "Email already registered"}`.

## `datapoint`

Katalog data yang bisa disebut di chat dengan `@kode`.

| Entity | Tabel | Isi |
|---|---|---|
| `DataPoint` | `data_points` | Kode (PK), nama, deskripsi, kategori, aktif |
| `ApiReference` | `api_references` | Contoh endpoint API untuk data point (URI, method, contoh request/response) |
| `HtmlReference` | `html_references` | Contoh komponen HTML/CSS/JS untuk data point |

`POST /api/data-points/context` menerima daftar kode dan mengembalikan `{data_points, api_references, html_references}`. Konteks yang sama dipakai `ChatService` sebelum memanggil LLM.

## `widget`

| Entity | Tabel | Isi |
|---|---|---|
| `Widget` | `widgets` | Nama, deskripsi, status, versi aktif (`current_version_id`), session Gemini |
| `WidgetVersion` | `widget_versions` | Nomor versi, `html_content`, `rules_sql`, pesan chat asal |
| `VersionDataPoint` | `version_data_points` | Data point yang dipakai sebuah versi |

- Status widget: `draft` (awal), `archived`, `deleted`.
- `DELETE /api/widgets/{id}` adalah **soft delete** (status `deleted`); widget `deleted` tidak muncul di listing dan dianggap tidak ada.
- `POST /api/widgets/{id}/versions`:
  - tanpa `version_number` → versi baru (nomor terakhir + 1), lalu menjadi `current_version_id`;
  - dengan `version_number` → memperbarui `html_content` dan `rules_sql` versi itu;
  - `card_content` (bila ada) disimpan ke `carding`.

## `carding`

- Tabel `carding_version`: konten kartu JSON (`json_content`) dan `rules_sql` per versi widget.
- Hanya **satu kartu aktif** per widget; aturan ini dijaga index unik di database.
- Kartu aktif menjadi sumber `rules_sql` default untuk SQL preview.

## `chat`

| Kelas | Fungsi |
|---|---|
| `ChatMessage` (`chat_messages`) | Pesan `user`/`assistant`, `content`, `metadata` JSON (`html`, `card`, `query`, mention) |
| `ChatService` | Alur kirim pesan (lihat di bawah) |
| `ChatController` | REST: `/api/chat/**` |
| `ChatSseController` + `SseWriter` | SSE: `/api/chat-sse/**` |

Alur satu pesan:
1. Pesan pertama (`POST .../widgets`) membuat widget `draft` baru; pesan berikutnya memakai widget yang ada.
2. Mention `@kode` diambil dari pesan, lalu konteks data point dimuat.
3. Riwayat chat widget + konteks + system prompt dikirim ke provider LLM aktif.
4. Jawaban LLM diurai menjadi `{content, html, card, query}`.
5. Widget baru (bila ada), pesan user, dan pesan assistant disimpan dalam **satu** transaksi setelah LLM selesai (lihat [ADR 0003](../adr/0003-chat-persisted-synchronously.md)).

Pada riwayat (`GET .../history`), hanya pesan terakhir yang memiliki `html`/`query` yang mempertahankan nilainya; pesan lama di-null-kan supaya respons tidak membengkak.
