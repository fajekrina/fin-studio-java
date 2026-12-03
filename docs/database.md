# Database

Database utama: **Oracle 23ai/26ai**. PostgreSQL masih didukung sebagai database kedua (skema setara di folder Flyway terpisah). Driver: `ojdbc11` (JDBC thin, pure Java), jadi Oracle Instant Client tidak diperlukan.

## Skema

```mermaid
erDiagram
    users ||--o{ widgets : owns
    users ||--o{ chat_messages : writes
    widgets ||--o{ chat_messages : has
    widgets ||--o{ widget_versions : has
    widgets ||--o{ carding_version : has
    widget_versions ||--o{ version_data_points : uses
    chat_messages ||--o{ carding_version : "source of"
    data_points ||--o{ api_references : has
    data_points ||--o{ html_references : has
```

| Tabel | Isi |
|---|---|
| `users` | User (ULID, email unik, hash bcrypt) |
| `data_points` | Katalog data point (`data_point_code` sebagai PK) |
| `api_references` | Contoh endpoint API per data point |
| `html_references` | Contoh komponen HTML/CSS/JS per data point |
| `widgets` | Widget: status, versi aktif, session Gemini |
| `chat_messages` | Pesan chat per widget, `metadata` JSON |
| `widget_versions` | Versi HTML + `rules_sql` per widget |
| `version_data_points` | Data point yang dipakai sebuah versi |
| `carding_version` | Kartu JSON + `rules_sql` per versi; maksimal satu yang aktif per widget |

Semua ID adalah ULID `VARCHAR2(26)`, kecuali `data_point_code`. Kolom `created_at`/`updated_at` diisi database saat insert/update.

## Flyway

```text
src/main/resources/db/
├── migration/oracle/       V1__baseline.sql, ...
├── migration/postgresql/   V1__baseline.sql, ...
└── seed-local/             R__seed_local.sql (hanya profil local, sintaks Oracle)
```

- Folder dipilih otomatis sesuai database yang terhubung: `spring.flyway.locations: classpath:db/migration/{vendor}`.
- Hibernate berjalan dengan `ddl-auto: validate`: aplikasi gagal start bila entity tidak cocok dengan skema.
- **Setiap perubahan skema ditulis di kedua folder** dengan nomor versi yang sama.
- `baseline-on-migrate: true`: database PostgreSQL lama yang sudah berisi tabel tidak menjalankan ulang V1. Schema kosong menjalankan V1 penuh.

### Pemetaan tipe Oracle

| PostgreSQL | Oracle | Entity JPA |
|---|---|---|
| `VARCHAR(n)` | `VARCHAR2(n CHAR)` (panjang per karakter) | `String` |
| `TEXT` | `CLOB` | `String` + `@Column(length = Length.LONG32)` |
| `BOOLEAN` | `BOOLEAN` (23ai+) | `boolean` |
| `JSON` / `JSONB` | `JSON` (21c+) | `Map<String, Object>` + `@JdbcTypeCode(SqlTypes.JSON)` |
| `TIMESTAMP` | `TIMESTAMP(6)` | `LocalDateTime` |
| `TIMESTAMP WITH TIME ZONE` | `TIMESTAMP(6) WITH TIME ZONE` | `OffsetDateTime` |
| `now()` | `LOCALTIMESTAMP` | `@CurrentTimestamp(source = DB)` |
| Unique index `... WHERE is_active = true` | Function-based index `(CASE WHEN is_active = TRUE THEN widget_id END)` | — |

`Length.LONG32` dipakai, bukan `@Lob`, karena `@Lob` di PostgreSQL menjadi `oid`. Dengan `LONG32`, entity yang sama menjadi `clob` di Oracle dan `text` di PostgreSQL.

Untuk Oracle 19c (tanpa `BOOLEAN` dan `JSON` native), `oracle/V1` perlu memakai `NUMBER(1,0)` dan `BLOB` + `CHECK (... IS JSON)`. Entity tidak perlu diubah karena Hibernate menyesuaikan pemetaan dengan versi database.

## Oracle lokal

Contoh: Oracle AI Database 26ai Free, PDB `freepdb1`, port `1521`.

```powershell
# 1. Buat user (password SYS dibutuhkan; tiga password user diminta interaktif)
sqlplus sys@//localhost:1521/freepdb1 as sysdba "@tools/oracle/create-users.sql"
# 2. Isi .env
copy .env.example .env
# 3. Jalankan aplikasi sekali supaya Flyway membuat tabel
.\gradlew.bat bootRun --args='--spring.profiles.active=local'
# 4. Beri hak baca ke user SQL preview
sqlplus finstudio@//localhost:1521/freepdb1 "@tools/oracle/grant-readonly.sql"
```

| User | Dipakai oleh | Hak |
|---|---|---|
| `FINSTUDIO` | Profil `local` | Pemilik tabel |
| `FINSTUDIO_TEST` | Profil `test` | Pemilik tabel test. **Schema dihapus setiap kali test jalan** |
| `FINSTUDIO_RO` | SQL preview | `SELECT` saja. Skrip lokal memberi akses ke semua tabel kecuali `USERS` |

Dengan Docker: `docker compose up oracle` menjalankan Oracle Free dan membuat user `finstudio` (lihat [Dockerfile & deploy](dockerfile.md)).

Untuk melihat data: SQL Developer, SQLcl, atau ekstensi Oracle untuk VS Code.

### Cek parameter database

```sql
SELECT banner_full FROM v$version;
SELECT value FROM nls_database_parameters WHERE parameter = 'NLS_CHARACTERSET';   -- harus AL32UTF8
SELECT name, value FROM v$parameter WHERE name IN ('max_string_size','compatible');
```

## Perilaku khas Oracle

| Perilaku | Dampak | Penanganan |
|---|---|---|
| String kosong `''` disimpan sebagai `NULL` | Kolom nullable terbaca `null`, kolom `NOT NULL` menolak `""` (`ORA-01400`) | Field teks wajib di request (`content` chat, `html_content`, `response_example`, `name`, `code`, ...) diberi `@Size(min = 1)`: `""` ditolak **422** `string_too_short` sebelum LLM/DB dipanggil. Jawaban LLM dengan `content` kosong menjadi error `ValueError`. Field opsional (`description`, ...) berisi `""` tersimpan dan terbaca sebagai `null`. Perilaku database didokumentasikan `PersistenceMappingTest.emptyStringIsNullInOracle` |
| `CLOB` tidak bisa di `ORDER BY`/`GROUP BY`/`DISTINCT`/`=` | Query baru harus menghindarinya | Query yang ada tidak memakainya |
| Nama kolom tanpa kutip dikembalikan huruf besar | Hasil SQL preview | Diubah ke huruf kecil oleh `SqlPreviewService` |
| `;` di akhir statement ditolak driver | SQL preview | Dibuang sebelum eksekusi |
| `Connection#setReadOnly` diabaikan driver | SQL preview | Memakai `SET TRANSACTION READ ONLY` |
| Tipe `JSON` (biner) secara spesifikasi tidak menjamin urutan key | `chat_messages.metadata` | Uji di 26ai Free: urutan key input dipertahankan (`{"b":1,"a":2}` tetap). Ganti ke `CLOB IS JSON` hanya bila suatu saat terbukti berubah |
| Zona waktu sesi mengikuti JVM | `DEFAULT LOCALTIMESTAMP` | Pakukan zona waktu JVM (`-Duser.timezone`/`TZ`) sama dengan `DB_TIME_ZONE` |

## Memindahkan data dari PostgreSQL

Gunakan `tools/oracle-migrate` (`.\gradlew.bat oracleMigrate --args="audit|copy|verify|rules-sql"`): audit string kosong, salin 9 tabel dalam urutan foreign key, verifikasi per baris dengan checksum, dan uji `rules_sql` di Oracle. Detail: [tools/oracle-migrate/README.md](../tools/oracle-migrate/README.md).

## PostgreSQL

- Isi `DB_URL=jdbc:postgresql://<host>:5432/<db>`; Flyway otomatis memakai `db/migration/postgresql`.
- Test PostgreSQL bertag `postgres` dan dijalankan dengan `./gradlew postgresTest` (lihat [Testing](testing.md)).
