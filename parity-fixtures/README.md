# parity-fixtures

Pasangan request/response yang direkam dari service fin-studio Python. `./gradlew parityTest` mengirim request yang sama ke service Java dan membandingkan responsnya, untuk memastikan kontrak API tetap sama. Folder ini masih kosong sampai fixture direkam.

## Merekam (terhadap service Python)
1. Jalankan service Python di atas salinan database, dengan provider LLM diarahkan ke WireMock yang memutar ulang respons LLM rekaman.
2. Rekam:
   ```bash
   PYTHON_BASE_URL=https://<python-host> python tools/parity/record.py --requests tools/parity/requests.json --out parity-fixtures
   ```
3. Commit file `*.json` yang dihasilkan. Pastikan tidak ada data nasabah asli atau secret di dalamnya.

## Replay (terhadap service Java)
Jalankan service Java di atas **data yang sama** (bila service Java memakai Oracle, salin datanya ke Oracle lebih dulu) dengan WireMock LLM yang sama, lalu:
```bash
./gradlew parityTest -Dparity.baseUrl=https://<java-host>
```

Aturan perbandingan (`ParityReplayTest`):
- nilai ULID cukup sama-sama berupa ULID;
- `created_at`, `updated_at`, `as_of_date`, dan `processing_time` hanya dicek null atau tidaknya;
- `type` pada event error SSE diabaikan;
- HTML hanya dibandingkan bila `compare_html=true`, setelah normalisasi whitespace.

Setiap selisih harus diperbaiki di Java atau diputuskan sebagai perbedaan yang diterima.
