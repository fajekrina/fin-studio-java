package id.co.bni.finstudio.llm.application;

import id.co.bni.finstudio.common.config.FinStudioProperties;
import id.co.bni.finstudio.llm.port.LlmCallContext;
import id.co.bni.finstudio.llm.port.LlmClient;
import id.co.bni.finstudio.llm.port.LlmMessage;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

/**
 * Setara {@code domains/llm/_service.py}. Max tokens & temperature dari konfigurasi GROQ untuk semua provider
 * (sama seperti Python). Panggilan LLM dibungkus observation (provider, mode) tanpa atribut prompt.
 */
@Service
public class LlmService {

    private final LlmClient client;
    private final FinStudioProperties.Groq limits;
    private final ObservationRegistry observations;
    private final String widgetSystemPrompt;
    private final String conversationSystemPrompt;

    public LlmService(LlmClient client, FinStudioProperties properties, ObservationRegistry observations) {
        this.client = client;
        this.limits = properties.groq();
        this.observations = observations;
        // Prompt asli disalin byte-per-byte dari Python; instruksi dialek Oracle ditambahkan terpisah bila diminta.
        this.widgetSystemPrompt = readPrompt("prompts/widget-system.txt")
                + (properties.llmSqlDialect() == FinStudioProperties.SqlDialect.ORACLE
                        ? readPrompt("prompts/sql-dialect-oracle.txt") : "");
        this.conversationSystemPrompt = readPrompt("prompts/conversation-system.txt");
    }

    public String providerName() {
        return client.providerName();
    }

    public LlmClient client() {
        return client;
    }

    public GenerateResponse generate(String prompt, LlmCallContext context) {
        boolean widget = LlmResponseParser.isHtmlRequest(prompt);
        List<LlmMessage> messages = List.of(
                new LlmMessage("system", widget ? widgetSystemPrompt : conversationSystemPrompt),
                new LlmMessage("user", prompt));
        int maxTokens = widget ? limits.maxTokensHtml() : limits.maxTokensConversation();

        String raw = Observation.createNotStarted("finstudio.llm.complete", observations)
                .lowCardinalityKeyValue("provider", client.providerName())
                .lowCardinalityKeyValue("mode", widget ? "widget" : "conversation")
                .observe(() -> client.complete(messages, maxTokens, limits.temperature(), context));
        return LlmResponseParser.parse(raw, widget ? "Widget generated" : "Conversation response");
    }

    String widgetSystemPrompt() {
        return widgetSystemPrompt;
    }

    String conversationSystemPrompt() {
        return conversationSystemPrompt;
    }

    private static String readPrompt(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("System prompt not found: " + path, e);
        }
    }
}
