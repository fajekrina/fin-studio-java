package id.co.bni.finstudio.llm.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import id.co.bni.finstudio.llm.port.LlmCallContext;
import id.co.bni.finstudio.llm.port.LlmMessage;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Provider stub (offline, profil local): format jawaban dan query Oracle untuk SQL preview lokal. */
class StubLlmClientTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void answersWithFixedJsonAndOracleQuery() {
        List<String> processing = new ArrayList<>();
        LlmCallContext context = new LlmCallContext(null, (agent, content, time) -> processing.add(content));

        String raw = new StubLlmClient(json).complete(
                List.of(new LlmMessage("system", "abaikan"), new LlmMessage("user", "Buat kartu")), 100, 0.7, context);
        JsonNode answer = json.readTree(raw);

        assertThat(answer.get("content").asString()).isEqualTo("[stub] Buat kartu");
        assertThat(answer.get("html").asString()).contains("{{ nama }}");
        assertThat(answer.get("card").get("description").asString()).isEqualTo("Buat kartu");
        assertThat(answer.get("query").asString())
                .isEqualTo(StubLlmClient.STUB_QUERY)
                .contains("FETCH FIRST")
                .doesNotContain("LIMIT");
        assertThat(processing).containsExactly("stub_agent processing -> Buat kartu");
        assertThat(new StubLlmClient(json).providerName()).isEqualTo("stub");
    }
}
