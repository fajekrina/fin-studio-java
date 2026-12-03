# Arsitektur aplikasi

Aplikasi disusun per **fitur** (package-by-feature). Setiap fitur dibagi menjadi layer dengan arah dependensi satu arah, mengikuti prinsip Clean Architecture yang juga dipakai fin-studio Python:

| Layer | Isi | Boleh bergantung pada |
|---|---|---|
| `web` | Controller REST/SSE, mapping request/response | `application`, `domain` (kecuali repository) |
| `application` | Service (use case), DTO | `domain`, `port` |
| `domain` | Entity JPA, repository Spring Data | — |
| `port` | Interface untuk layanan luar (mis. `LlmClient`) | `domain` |
| `infrastructure` | Implementasi port (client HTTP LLM) | `port` |

Padanan dengan paket Python:

| Python | Java |
|---|---|
| `http_app` (routes) | `*.web` |
| `domains/*/_service.py`, `dto.py` | `*.application` |
| `domains/*/_models.py`, repository | `*.domain` |
| `gateways` | `llm.infrastructure` |
| `common`, `bootstrap` | `common` + auto-configuration Spring Boot |
| `dramatiq_worker` | Tidak ada (lihat [ADR 0003](adr/0003-chat-persisted-synchronously.md)) |
| `migrations` (Alembic) | Flyway (`src/main/resources/db/migration/{vendor}`) |

## Paket

```text
id.co.bni.finstudio
├── common/      config, error, id, mention, persistence, web
├── user/        domain · application · web
├── datapoint/   domain · application · web
├── widget/      domain · application · web
├── carding/     domain
├── chat/        domain · application · web
├── llm/         port · application · infrastructure · web
└── preview/     controller + service (render template, SQL preview)
```

```mermaid
flowchart TD
    subgraph web["web (HTTP / SSE)"]
        ChatController
        ChatSseController
        WidgetController
        DataPointController
        UserController
        PreviewController
        GenerateController
    end
    subgraph application
        ChatService
        WidgetService
        DataPointService
        UserService
        LlmService
        PreviewService
        SqlPreviewService
    end
    subgraph domain["domain (JPA)"]
        Widget
        WidgetVersion
        CardingVersion
        ChatMessage
        DataPoint
        User
    end
    subgraph llm_port["llm.port"]
        LlmClient
    end
    subgraph infrastructure["llm.infrastructure"]
        OpenAiCompatibleClient
        GeminiAgentClient
        GeminiAgentSseClient
        StubLlmClient
    end

    web --> application
    application --> domain
    application --> llm_port
    infrastructure -. implements .-> llm_port
```

## Aturan dependensi

Aturan dijaga otomatis oleh `ArchitectureTest` (ArchUnit) setiap kali `./gradlew test` jalan:
- `..domain..` tidak boleh bergantung pada `..web..` atau `..infrastructure..`;
- `..application..` tidak boleh bergantung pada `..web..`;
- `..web..` tidak boleh memakai `Repository` secara langsung; akses data selalu lewat service.

## Dependency injection

Python memakai container DI sendiri (`bootstrap/di_container.py`). Di sini container-nya adalah Spring:
- komponen diberi `@Service`, `@Component`, atau `@RestController`, dan dependensi diterima lewat **constructor** (tanpa field injection);
- implementasi `LlmClient` dipilih sekali saat start oleh `LlmClientConfiguration` berdasarkan `LLM_PROVIDER`. Service hanya mengenal interface `LlmClient`, sehingga provider bisa diganti tanpa mengubah logika chat;
- konfigurasi dibaca ke record immutable `FinStudioProperties` (`fin-studio.*`).

## Transaksi dan panggilan LLM

Panggilan LLM bisa berlangsung beberapa menit. `ChatService` karena itu tidak pernah menahan koneksi database selama menunggu LLM:
1. baca widget dalam transaksi singkat;
2. panggil LLM di luar transaksi;
3. simpan widget baru (jika ada), pesan user, pesan assistant, dan session Gemini dalam **satu** transaksi singkat.

Jika LLM gagal, tidak ada yang tersimpan.

## Thread

Virtual thread aktif (`spring.threads.virtual.enabled=true`). Request SSE yang menunggu LLM tidak memakan platform thread, sehingga banyak stream bisa berjalan bersamaan.

## Observability

- Trace dan log diekspor lewat OpenTelemetry (OTLP) bila `OTEL_EXPORTER_OTLP_ENDPOINT` di-set.
- Panggilan LLM dicatat sebagai observation `finstudio.llm.complete` (provider, mode), **tanpa** isi prompt.
- Health: `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness` di port management.
- Profil `staging`/`production` menulis log JSON (format ECS).
