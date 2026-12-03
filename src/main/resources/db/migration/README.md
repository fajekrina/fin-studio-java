# db/migration/{vendor}

Flyway memilih folder sesuai database yang terhubung (`spring.flyway.locations: classpath:db/migration/{vendor}`):

| Folder | Database |
|---|---|
| `oracle/` | Oracle 23ai/26ai (database utama) |
| `postgresql/` | PostgreSQL |

- **Setiap perubahan skema wajib ditulis di kedua folder** dengan nomor versi yang sama.
- `oracle/V1__baseline.sql`: pemetaan tipe ada di kepala file; unique partial index PostgreSQL diganti function-based index.
- `postgresql/V1__baseline.sql`: setara skema Alembic fin-studio Python; memuat unique partial index `carding_version` dan index `updated_at DESC` pada `widgets`.

Detail: [docs/database.md](../../../../../docs/database.md).
