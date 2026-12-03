package id.co.bni.finstudio;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;

/**
 * Context lengkap di atas PostgreSQL asli (profil default, DB_URL/DB_USERNAME/DB_PASSWORD dari service CI).
 * Hanya dijalankan oleh task {@code postgresTest} di CI; dilewati {@code test} lokal.
 */
@Tag("postgres")
@SpringBootTest(webEnvironment = WebEnvironment.NONE)
class PostgresSmokeTest {

    @Test
    void contextLoadsAgainstPostgres() {
    }
}
