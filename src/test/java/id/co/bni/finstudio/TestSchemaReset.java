package id.co.bni.finstudio;

import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Database test (Oracle) menyimpan data secara permanen, jadi schema test dibersihkan
 * lalu dimigrasi ulang setiap kali context {@code @SpringBootTest} dibuat. {@code @DataJpaTest} tidak memuat bean
 * ini dan cukup mengandalkan rollback transaksi.
 *
 * <p>Pengaman: clean hanya dijalankan bila user DB berakhiran {@code _TEST}, supaya salah konfigurasi
 * {@code TEST_DB_*} tidak pernah menghapus schema aplikasi.
 */
@Configuration(proxyBeanMethods = false)
@Profile("test")
class TestSchemaReset {

    @Bean
    FlywayMigrationStrategy cleanThenMigrate(@Value("${spring.datasource.username:}") String username) {
        return flyway -> {
            if (!username.toUpperCase(Locale.ROOT).endsWith("_TEST")) {
                throw new IllegalStateException(
                        "Profil test menolak membersihkan schema '" + username + "': user DB test harus berakhiran _TEST");
            }
            flyway.clean();
            flyway.migrate();
        };
    }
}
