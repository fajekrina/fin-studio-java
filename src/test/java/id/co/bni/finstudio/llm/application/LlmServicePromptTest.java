package id.co.bni.finstudio.llm.application;

import static org.assertj.core.api.Assertions.assertThat;

import id.co.bni.finstudio.common.config.FinStudioProperties;
import io.micrometer.observation.ObservationRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.core.io.ClassPathResource;

/** Dialek SQL di system prompt widget: default = prompt asli Python; oracle = prompt asli + instruksi Oracle. */
class LlmServicePromptTest {

    private static FinStudioProperties properties(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values))
                .bindOrCreate("fin-studio", FinStudioProperties.class);
    }

    private static String resource(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void defaultDialectKeepsPythonPromptUnchanged() throws IOException {
        FinStudioProperties props = properties(Map.of());
        assertThat(props.llmSqlDialect()).isEqualTo(FinStudioProperties.SqlDialect.POSTGRESQL);

        LlmService service = new LlmService(null, props, ObservationRegistry.NOOP);
        assertThat(service.widgetSystemPrompt()).isEqualTo(resource("prompts/widget-system.txt"));
        assertThat(service.conversationSystemPrompt()).isEqualTo(resource("prompts/conversation-system.txt"));
    }

    @Test
    void oracleDialectAppendsOracleInstructionsToWidgetPromptOnly() throws IOException {
        LlmService service = new LlmService(null, properties(Map.of("fin-studio.llm-sql-dialect", "oracle")),
                ObservationRegistry.NOOP);

        assertThat(service.widgetSystemPrompt())
                .startsWith(resource("prompts/widget-system.txt"))
                .endsWith(resource("prompts/sql-dialect-oracle.txt"))
                .contains("FETCH FIRST n ROWS ONLY instead of LIMIT");
        assertThat(service.conversationSystemPrompt()).isEqualTo(resource("prompts/conversation-system.txt"));
    }
}
