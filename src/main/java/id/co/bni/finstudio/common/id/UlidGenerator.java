package id.co.bni.finstudio.common.id;

import com.github.f4b6a3.ulid.UlidCreator;

/** Setara {@code common/ulid.py}: ULID 26 karakter, disimpan sebagai varchar(26). */
public final class UlidGenerator {

    private UlidGenerator() {}

    public static String newId() {
        return UlidCreator.getUlid().toString();
    }
}
