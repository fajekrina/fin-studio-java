---
status: accepted
date: 2026-12-03
---
# Oracle sebagai database utama, PostgreSQL tetap didukung

## Konteks dan masalah

Service harus berjalan di atas Oracle. Skema awal (dan data yang sudah ada dari fin-studio Python) berada di PostgreSQL. Selain itu, development lokal dan test sebelumnya memakai H2, yang perilakunya berbeda dari database produksi.

## Opsi yang dipertimbangkan

* Oracle saja: hapus PostgreSQL dan H2
* Oracle + PostgreSQL: skema per vendor, entity yang sama
* Tetap H2 untuk development/test, Oracle hanya di server

## Keputusan

Dipilih **Oracle + PostgreSQL**:
* Flyway memilih folder sesuai database: `db/migration/{vendor}`;
* entity ditulis portabel: kolom teks panjang memakai `@Column(length = Length.LONG32)` (CLOB di Oracle, `text` di PostgreSQL), JSON memakai `@JdbcTypeCode(SqlTypes.JSON)`;
* **H2 dihapus**: development dan test memakai Oracle sungguhan (Oracle Free lokal, service Oracle di CI).

### Konsekuensi

* Baik: test berjalan di database yang sama dengan produksi, sehingga perilaku seperti `''` = `NULL`, CLOB, dan nama kolom huruf besar langsung terlihat.
* Baik: aplikasi tetap bisa dijalankan di atas PostgreSQL selama data lama masih di sana.
* Buruk: setiap perubahan skema ditulis dua kali (satu per vendor) sampai PostgreSQL tidak dipakai lagi.
* Buruk: test butuh Oracle berjalan (lokal atau container), lebih berat dibanding H2.
* Skema Oracle memakai tipe native 23ai+ (`BOOLEAN`, `JSON`). Untuk Oracle 19c, hanya `oracle/V1` yang perlu disesuaikan.

Detail: [Database](../database.md).
