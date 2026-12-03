# fin-studio-service

Backend **Web Builder Platform** fin-studio dalam Java 21 + Spring Boot 4.1. Kontrak HTTP-nya (path, body, format JSON, format SSE, format error) sama dengan service fin-studio Python (FastAPI), sehingga frontend yang sama bisa dipakai tanpa perubahan.

Pengguna membuat **widget** (tampilan HTML + kartu JSON + aturan SQL) lewat percakapan dengan LLM. Pesan chat bisa menyebut **data point** dengan `@kode`; konteks data point itu (referensi API dan HTML) ikut dikirim ke LLM. Setiap hasil disimpan sebagai **versi widget** yang bisa di-preview dengan data nasabah dummy.

## Isi dokumentasi

| Halaman | Isi |
|---|---|
| [Arsitektur](architecture.md) | Paket, layer, aturan dependensi, dependency injection |
| [Paket: common](packages/common.md) | Konfigurasi, format error, ULID, mention, autentikasi |
| [Paket: domain](packages/domains.md) | `user`, `datapoint`, `widget`, `carding`, `chat` |
| [Paket: llm](packages/llm.md) | Provider LLM (Groq, OpenRouter, Gemini REST/SSE, stub) |
| [Paket: preview](packages/preview.md) | Render template Jinja dan SQL preview |
| [Database](database.md) | Skema, Flyway, Oracle lokal, perilaku khas Oracle |
| [Dokumentasi API](api-documentation.md) | Semua endpoint, format SSE, format error, contoh alur |
| [Autentikasi API key](api-key-authentication.md) | Format `API_KEY`, header, status saat ini |
| [Konfigurasi](configuration.md) | Profil Spring dan environment variable |
| [Testing](testing.md) | Jenis test, profil `test`, CI |
| [Dockerfile & deploy](dockerfile.md) | Image, `compose.yaml`, port, health check |
| [ADR](adr/summary.md) | Catatan keputusan arsitektur |

## Mulai cepat

Lihat [README](../README.md#mulai-cepat).
