package id.co.bni.finstudio.common.web;

import id.co.bni.finstudio.common.config.FinStudioProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Setara {@code http_app/routes/auth.py}. Saat ini belum dipasang ke endpoint mana pun (di Python hanya dipakai
 * endpoint {@code /hello} yang tidak diporting); disiapkan sebagai komponen untuk fase autentikasi berikutnya.
 *
 * <p>Format {@code API_KEY}: satu key ({@code "secret"}) atau beberapa key berlabel
 * ({@code "key1:admin,key2:readonly"}). Header: {@code X-API-Key} atau {@code Authorization: Bearer}.
 */
@Component
public class ApiKeyAuthenticator {

    private final Map<String, String> keys;

    public ApiKeyAuthenticator(FinStudioProperties properties) {
        this.keys = parse(properties.apiKey());
    }

    /** {@code _parse_api_keys}: key → label (default "default"). */
    static Map<String, String> parse(String config) {
        Map<String, String> result = new LinkedHashMap<>();
        if (config == null || config.isEmpty()) {
            return result;
        }
        String[] pairs = config.contains(",") ? config.split(",", -1) : new String[] {config};
        for (String raw : pairs) {
            String pair = raw.strip();
            int colon = pair.indexOf(':');
            if (colon >= 0) {
                result.put(pair.substring(0, colon).strip(), pair.substring(colon + 1).strip());
            } else {
                result.put(pair, "default");
            }
        }
        return result;
    }

    /**
     * {@code _validate_api_key}: label key yang cocok; {@code development-mode} jika API_KEY tidak dikonfigurasi;
     * kosong jika key tidak ada/tidak valid. Perbandingan constant-time.
     */
    public Optional<String> validate(String providedKey) {
        if (providedKey == null || providedKey.isEmpty()) {
            return Optional.empty();
        }
        if (keys.isEmpty()) {
            return Optional.of("development-mode");
        }
        byte[] provided = providedKey.getBytes(StandardCharsets.UTF_8);
        for (Map.Entry<String, String> entry : keys.entrySet()) {
            if (MessageDigest.isEqual(provided, entry.getKey().getBytes(StandardCharsets.UTF_8))) {
                return Optional.of(entry.getValue());
            }
        }
        return Optional.empty();
    }

    /** Ambil key dari {@code X-API-Key}, atau dari {@code Authorization: Bearer ...}. */
    public static String extractKey(String apiKeyHeader, String authorizationHeader) {
        if (apiKeyHeader != null && !apiKeyHeader.isEmpty()) {
            return apiKeyHeader;
        }
        if (authorizationHeader != null && authorizationHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return authorizationHeader.substring(7).strip();
        }
        return null;
    }

    public boolean isConfigured() {
        return !keys.isEmpty();
    }
}
