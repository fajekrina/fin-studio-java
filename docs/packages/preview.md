# Paket `preview`

Menampilkan widget dan menjalankan aturan SQL-nya. Padanan `http_app/routes/preview.py` di fin-studio Python.

## Preview HTML

`GET /widgets/{widget_id}/preview` (juga `/api/widgets/{widget_id}/preview`) merender `html_content` versi terbaru sebagai **template Jinja** dan mengembalikan `text/html`.

Konteks template:

| Variabel | Isi |
|---|---|
| `widget_id`, `widget_title`, `widget_description` | Data widget |
| `request.query_params`, `request.url` | Query string dan URL request |
| Data nasabah dummy | Dibuat `DummyCustomerDataGenerator` setiap request: profil (`cif`, `nama`, `segmen`, `age`, `risk_profile`, ...), transaksi 30 hari (`has_txn_*_30d`, `total_*_spend_30d`, ...), portofolio (`portfolio_*_active`, ...) |

- Setiap query string **menimpa** data dummy dengan nama yang sama.
- Nilai query string dikonversi:
  - `true`/`false` → boolean;
  - hanya digit → integer;
  - format angka lain (`1.5`, `-5`) → desimal;
  - selain itu tetap string.
- Untuk key yang berulang, yang dipakai nilai terakhir.
- Contoh: `/widgets/{id}/preview?nama=Budi&segmen=Affluent&age=40`.

Error:

| Kondisi | Status | `detail` |
|---|---|---|
| Widget tidak ada / `deleted` | 404 | `Widget not found` |
| Widget belum punya versi | 404 | `Widget Version not found` |
| Versi terbaru tanpa HTML | 404 | `No HTML content found for this widget` |

### Keamanan template
Template dirender dengan Jinjava dalam mode ketat (`TemplateRenderer`):
- tag `include`, `import`, `from`, dan `extends` dimatikan, dan akses file selalu ditolak;
- tidak ada interpretasi bertingkat; kedalaman dan ukuran output dibatasi;
- konteks hanya berisi map dan nilai sederhana, tanpa objek Java.

Perbedaan kecil dengan Jinja2 Python: `None` dirender kosong, boolean dirender `true`/`false`, dan float besar dirender gaya Java (`1.0E16`).

## SQL preview

`POST /widgets/{widget_id}/sql/preview` (juga `/api/...`), body `{"sql": "..."}`.

- Jika `sql` kosong, yang dijalankan adalah `rules_sql` dari **kartu aktif** widget.
- Respons selalu **200**: `{"success": true|false, "rows": [...], "count": n, "error": null|"..."}`.

Pengaman:

| Aturan | Pesan bila dilanggar |
|---|---|
| Fitur aktif (`SQL_PREVIEW_ENABLED`) | `SQL preview is disabled in this environment` |
| Harus diawali `SELECT` | `Only SELECT queries are allowed` |
| Hanya satu statement | `Only a single SELECT statement is allowed` |
| Transaksi read-only (`SET TRANSACTION READ ONLY`) | Error database |
| Query timeout (`SQL_PREVIEW_QUERY_TIMEOUT`, default 5 s) | Error database |
| Maksimum baris (`SQL_PREVIEW_MAX_ROWS`, default 1000) | Baris dipotong |

Koneksi:
- Bila `SQL_PREVIEW_DB_URL` di-set, query dijalankan lewat pool terpisah dengan user read-only. Di Oracle, `SQL_PREVIEW_DB_SCHEMA` menentukan schema pemilik tabel, jadi query tidak perlu prefiks schema.
- Bila tidak di-set, query memakai datasource utama (dengan peringatan di log). **Jangan** dipakai di produksi.

Normalisasi hasil:
- titik koma di akhir query dibuang (driver Oracle menolaknya);
- di Oracle, nama kolom tanpa kutip (`ANSWER`) diubah ke huruf kecil (`answer`); alias berkutip huruf campuran (`AS "Total"`) dibiarkan;
- tanggal/waktu menjadi string ISO; `CLOB` menjadi string; tipe khusus driver lain menjadi string.
