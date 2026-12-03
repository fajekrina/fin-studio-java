# tools/oracle-migrate

Alat command line untuk memindahkan data fin-studio dari PostgreSQL ke Oracle dan memeriksa hasilnya. Kode ada di source set Gradle `oracleMigrate` sehingga **tidak** ikut masuk `fin-studio-service.jar`.

## Konfigurasi

Lewat environment variable, atau file `.env` di root project. Password tidak pernah diterima lewat argumen.

| Env var | Isi |
|---|---|
| `SRC_DB_URL`, `SRC_DB_USERNAME`, `SRC_DB_PASSWORD` | Sumber PostgreSQL (`jdbc:postgresql://...`) |
| `TGT_DB_URL`, `TGT_DB_USERNAME`, `TGT_DB_PASSWORD` | Target Oracle (`jdbc:oracle:thin:@//...`), user pemilik tabel |
| `RULES_DB_URL`, `RULES_DB_USERNAME`, `RULES_DB_PASSWORD`, `RULES_DB_SCHEMA` | Opsional: user Oracle read-only untuk `rules-sql` |

Skema Oracle harus sudah dibuat Flyway (jalankan aplikasi sekali terhadap target).

## Mode

```powershell
.\gradlew.bat oracleMigrate --args="audit"
.\gradlew.bat oracleMigrate --args="copy"              # atau "copy --truncate"
.\gradlew.bat oracleMigrate --args="verify"
.\gradlew.bat oracleMigrate --args="rules-sql"
```

| Mode | Fungsi | Mengubah data |
|---|---|---|
| `audit` | Jumlah baris per tabel dan jumlah string kosong (`''`) per kolom teks di PostgreSQL. Kolom `NOT NULL` berisi `''` ditandai **BLOCKER** karena Oracle menyimpan `''` sebagai `NULL` | Tidak |
| `copy` | Menjalankan `audit` (berhenti bila ada blocker), lalu menyalin 9 tabel dalam urutan foreign key, batch 500 baris, satu transaksi per tabel, lalu `verify`. Target harus kosong; `--truncate` menghapus isi target lebih dulu | Ya (target) |
| `verify` | Membandingkan setiap baris lewat hash SHA-256 dari nilai kanonik: NULL = `''`, angka tanpa nol di belakang, waktu presisi mikrodetik (timestamptz sebagai UTC), JSON dengan key terurut. Melaporkan baris yang hilang, berlebih, atau berbeda (per primary key) | Tidak |
| `rules-sql` | Menjalankan `rules_sql` setiap kartu aktif di Oracle (read-only, 1 baris, timeout 5 s). Hasil: `OK`, `BISA_DIKONVERSI` (usulan konversi otomatis berhasil dan dicetak), atau `MANUAL`. `rules_sql` dibaca dari PostgreSQL bila `SRC_DB_*` di-set, selain itu dari Oracle | Tidak |

Konversi otomatis `rules-sql`: `LIMIT/OFFSET` → `FETCH FIRST`/`OFFSET ... ROWS`, `x ILIKE 'p'` → `UPPER(x) LIKE UPPER('p')`, `x::tipe` → `CAST(x AS tipe)`, `now()` → `SYSTIMESTAMP`, titik koma di akhir dibuang. Pola yang hanya dilaporkan: `INTERVAL '30 days'`, `date_trunc`, `string_agg`, array, operator JSON `->`/`->>`, `generate_series`.

Exit code: `0` berhasil, `1` ada selisih/blocker/gagal, `2` argumen atau konfigurasi salah.

## Test

Logika tanpa database (konversi SQL, normalisasi nilai, parsing `.env`, argumen) diuji oleh `RulesSqlLintTest` dan `ColumnValuesTest` di `src/test/java/.../tools/oraclemigrate`, dan ikut `./gradlew test`.
