package id.co.bni.finstudio.common.error;

/** Pesan validasi yang dipakai di anotasi DTO (harus konstanta compile-time). */
public final class ValidationMessages {

    /**
     * Field teks wajib yang dikirim sebagai {@code ""}. Ditolak karena Oracle menyimpan string kosong sebagai NULL
     * sehingga insert ke kolom NOT NULL akan gagal (docs/database.md). Teks mengikuti pesan Pydantic
     * {@code string_too_short}.
     */
    public static final String NON_EMPTY = "String should have at least 1 character";

    private ValidationMessages() {}
}
