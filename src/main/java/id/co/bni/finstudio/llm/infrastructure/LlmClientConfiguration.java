package id.co.bni.finstudio.llm.infrastructure;

import id.co.bni.finstudio.common.config.FinStudioProperties;
import id.co.bni.finstudio.llm.port.LlmClient;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/**
 * Pemilihan client LLM, setara {@code get_chat_service()} Python: {@code LLM_PROVIDER} = groq | gemini | openrouter;
 * untuk gemini, {@code GEMINI__USE_SSE} memilih SSE atau REST. Endpoint REST dan SSE memakai pilihan yang sama.
 */
@Configuration(proxyBeanMethods = false)
public class LlmClientConfiguration {

    @Bean
    public LlmClient llmClient(FinStudioProperties properties, JsonMapper jsonMapper) {
        HttpClient http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(30))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        return switch (properties.llmProvider()) {
            case GEMINI -> properties.gemini().useSse()
                    ? new GeminiAgentSseClient(properties.gemini(), http, jsonMapper)
                    : new GeminiAgentClient(properties.gemini(), http, jsonMapper);
            case OPENROUTER -> new OpenAiCompatibleClient("openrouter", "OpenRouter",
                    properties.openrouter().baseUrl(), properties.openrouter().apiKey(), properties.openrouter().model(),
                    properties.openrouter().timeout(), http, jsonMapper);
            case GROQ -> new OpenAiCompatibleClient("groq", "Groq", properties.groq().baseUrl(),
                    properties.groq().apiKey(), properties.groq().model(), properties.groq().timeout(), http,
                    jsonMapper);
            case STUB -> new StubLlmClient(jsonMapper);
        };
    }
}
