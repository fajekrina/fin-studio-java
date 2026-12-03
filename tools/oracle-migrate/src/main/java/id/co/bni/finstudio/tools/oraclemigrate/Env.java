package id.co.bni.finstudio.tools.oraclemigrate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Konfigurasi dari environment variable, dengan fallback ke file {@code .env} di working directory.
 * Password tidak pernah diterima lewat argumen command line (bisa terlihat di daftar proses).
 */
final class Env {

    private final Map<String, String> values = new HashMap<>();

    Env(Path dotEnv, Map<String, String> environment) {
        if (Files.isRegularFile(dotEnv)) {
            try {
                for (String line : Files.readAllLines(dotEnv, StandardCharsets.UTF_8)) {
                    parseLine(line).ifPresent(kv -> values.put(kv[0], kv[1]));
                }
            } catch (IOException e) {
                throw new IllegalStateException("Gagal membaca " + dotEnv + ": " + e.getMessage(), e);
            }
        }
        values.putAll(environment);
    }

    static Optional<String[]> parseLine(String raw) {
        String line = raw.strip();
        if (line.isEmpty() || line.startsWith("#")) {
            return Optional.empty();
        }
        int eq = line.indexOf('=');
        if (eq <= 0) {
            return Optional.empty();
        }
        String key = line.substring(0, eq).strip();
        String value = line.substring(eq + 1).strip();
        if (value.length() >= 2 && (value.startsWith("\"") && value.endsWith("\"")
                || value.startsWith("'") && value.endsWith("'"))) {
            value = value.substring(1, value.length() - 1);
        }
        return Optional.of(new String[] {key, value});
    }

    Optional<String> get(String key) {
        String v = values.get(key);
        return v == null || v.isBlank() ? Optional.empty() : Optional.of(v);
    }

    String require(String key) {
        return get(key).orElseThrow(() -> new IllegalArgumentException("Env var " + key + " belum di-set"));
    }

    /** Koneksi dari {@code <prefix>_URL}, {@code <prefix>_USERNAME}, {@code <prefix>_PASSWORD}. */
    Connection connect(String prefix, String expectedUrlPrefix) throws SQLException {
        String url = require(prefix + "_URL");
        if (!url.startsWith(expectedUrlPrefix)) {
            throw new IllegalArgumentException(prefix + "_URL harus diawali " + expectedUrlPrefix + ": " + url);
        }
        return DriverManager.getConnection(url, require(prefix + "_USERNAME"), get(prefix + "_PASSWORD").orElse(""));
    }

    boolean has(String prefix) {
        return get(prefix + "_URL").isPresent();
    }
}
