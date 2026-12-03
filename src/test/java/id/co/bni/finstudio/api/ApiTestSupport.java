package id.co.bni.finstudio.api;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import id.co.bni.finstudio.user.domain.User;
import id.co.bni.finstudio.user.domain.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Basis test API: konteks lengkap di atas Oracle (profil test), LLM diarahkan ke WireMock (tidak pernah LLM sungguhan).
 * Default provider: groq. Subclass bisa menimpa properti lewat {@code @DynamicPropertySource} sendiri.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "fin-studio.llm-provider=groq")
abstract class ApiTestSupport {

    static final String MOCK_USER = "01ARZ3NDEKTSV4RRFFQ69G5FAV";

    static final WireMockServer LLM = new WireMockServer(WireMockConfiguration.options().dynamicPort());

    static {
        LLM.start();
    }

    @DynamicPropertySource
    static void llmProperties(DynamicPropertyRegistry registry) {
        // Provider default (groq) ada di @TestPropertySource agar subclass bisa menimpanya lewat @DynamicPropertySource.
        registry.add("fin-studio.groq.base-url", LLM::baseUrl);
        registry.add("fin-studio.groq.api-key", () -> "test-key");
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected UserRepository users;

    @BeforeEach
    void ensureMockUser() {
        if (!users.existsById(MOCK_USER)) {
            users.saveAndFlush(new User(MOCK_USER, "mock@test.invalid", "Mock", "hash"));
        }
        LLM.resetAll();
    }
}
