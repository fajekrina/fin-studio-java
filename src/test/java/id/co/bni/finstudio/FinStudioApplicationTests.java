package id.co.bni.finstudio;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** Context lengkap (JPA + Flyway) di atas Oracle (profil test). Jalan lokal dan di CI. */
@SpringBootTest
@ActiveProfiles("test")
class FinStudioApplicationTests {

    @Test
    void contextLoads() {
    }
}
