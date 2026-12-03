# db/seed-local (profil local saja)

Seed mock user `01ARZ3NDEKTSV4RRFFQ69G5FAV` (user yang dipakai `CurrentUser`) dan 2 contoh data point, sintaks Oracle (`MERGE ... USING dual`). Tanpa password asli, jadi user ini tidak bisa dipakai login.

File `R__seed_local.sql` adalah migrasi *repeatable* Flyway sehingga tidak bentrok dengan nomor versi migrasi.
