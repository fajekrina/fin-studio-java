# Autentikasi API key

> **Status:** komponen `ApiKeyAuthenticator` sudah ada dan teruji, tetapi **belum dipasang ke endpoint mana pun**. Saat ini semua endpoint terbuka, jadi service harus berada di belakang gateway yang melakukan autentikasi. User saat ini selalu mock user (`CurrentUser`).

Perilakunya sama dengan `http_app/routes/auth.py` di fin-studio Python.

## Konfigurasi

Env var `API_KEY`:

| Nilai | Arti |
|---|---|
| kosong / tidak di-set | **Mode development**: key apa pun yang dikirim diterima dengan label `development-mode` |
| `secret` | Satu key, label `default` |
| `key1:admin,key2:readonly` | Beberapa key berlabel |

Membuat key acak:

```bash
openssl rand -hex 32
```

## Mengirim key

Salah satu header:

```http
X-API-Key: <key>
Authorization: Bearer <key>
```

`X-API-Key` diutamakan bila keduanya dikirim.

## Cara kerja

1. `ApiKeyAuthenticator.extractKey(xApiKey, authorization)` mengambil key dari header.
2. `validate(key)` mengembalikan label key yang cocok, `development-mode` bila `API_KEY` tidak dikonfigurasi, atau kosong bila key tidak ada/tidak valid.
3. Perbandingan key memakai `MessageDigest.isEqual` (constant-time) untuk mencegah timing attack.

## Memasang ke endpoint

Rencana pemasangan: sebuah filter/interceptor yang memanggil `extractKey` + `validate` dan membalas `401 {"detail": "Invalid or missing API key"}` bila hasilnya kosong. Endpoint `/ping` dan actuator dikecualikan.

## Test

`ApiKeyAuthenticatorTest` menguji parsing `API_KEY`, ekstraksi header, mode development, dan key tidak valid.
