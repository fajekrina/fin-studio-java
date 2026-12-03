package id.co.bni.finstudio.common.web;

import id.co.bni.finstudio.common.config.FinStudioProperties;
import org.springframework.stereotype.Component;

/**
 * Titik ganti autentikasi (belum ada login). Untuk sekarang selalu mengembalikan mock user ID dari konfigurasi,
 * setara {@code get_current_user_id()} di Python.
 */
@Component
public class CurrentUser {

    private final FinStudioProperties properties;

    public CurrentUser(FinStudioProperties properties) {
        this.properties = properties;
    }

    public String id() {
        return properties.mockUserId();
    }
}
