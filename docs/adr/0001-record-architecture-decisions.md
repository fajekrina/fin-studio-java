---
status: accepted
date: 2026-12-03
---
# Mencatat keputusan dengan MADR 3.0

## Konteks dan masalah

Keputusan arsitektur dan teknis di repo ini perlu dicatat supaya alasannya tetap bisa dipahami nanti. Format apa yang dipakai?

## Opsi yang dipertimbangkan

* [MADR](https://adr.github.io/madr/) 3.0.0, format yang sama dengan repo fin-studio Python
* Template Michael Nygard
* Tanpa format

## Keputusan

Dipilih **MADR 3.0.0**, karena:
* konsisten dengan repo fin-studio Python;
* ringkas, tetapi cukup terstruktur untuk mencatat konteks, opsi, dan konsekuensi.

Setiap ADR baru memakai [adr-template.md](adr-template.md), diberi nomor urut, dan didaftarkan di [summary.md](summary.md).
