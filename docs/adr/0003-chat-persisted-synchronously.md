---
status: accepted
date: 2026-12-03
---
# Pesan chat disimpan sinkron, tanpa antrean pesan

## Konteks dan masalah

Di fin-studio Python, pesan chat disimpan lewat task Dramatiq dengan broker Redis. Akibatnya:
* tanpa Redis (broker stub), pesan **tidak pernah** tersimpan;
* dengan Redis, worker bisa berjalan sebelum widget baru di-commit, sehingga terjadi error foreign key lalu retry;
* endpoint SSE menahan koneksi database selama panggilan LLM yang bisa memakan waktu beberapa menit.

## Opsi yang dipertimbangkan

* Simpan sinkron dalam satu transaksi setelah LLM selesai
* `@Async` + retry di dalam aplikasi
* Antrean pesan (Redis Streams, Kafka, Oracle AQ, tabel outbox)

## Keputusan

Dipilih **simpan sinkron**: `ChatService` memanggil LLM di luar transaksi, lalu menyimpan widget baru, pesan user, pesan assistant, dan session Gemini dalam **satu** transaksi singkat.

### Konsekuensi

* Baik: tidak ada Redis maupun worker; tidak ada error FK; pesan selalu konsisten dengan widget.
* Baik: koneksi database hanya dipakai beberapa milidetik per pesan, bukan selama LLM berjalan.
* Buruk: tidak ada retry otomatis bila penyimpanan gagal setelah LLM menjawab; pengguna harus mengirim ulang pesannya.
* Bila nanti dibutuhkan pemrosesan asinkron yang tahan gagal, opsi yang disarankan adalah tabel outbox di database yang sama (tanpa infrastruktur tambahan).
