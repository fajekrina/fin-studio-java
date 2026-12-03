package id.co.bni.finstudio.llm.infrastructure;

import id.co.bni.finstudio.llm.port.LlmCallContext;
import id.co.bni.finstudio.llm.port.LlmClient;
import id.co.bni.finstudio.llm.port.LlmMessage;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Provider {@code stub}: LLM offline untuk development lokal (default profil local). Tidak ada request keluar,
 * sehingga tidak ada data yang terkirim ke LLM eksternal. Bukan bagian dari parity.
 */
public class StubLlmClient implements LlmClient {

    static final String STUB_QUERY =
            "SELECT data_point_code, name, category FROM data_points ORDER BY data_point_code FETCH FIRST 10 ROWS ONLY";


    private final JsonMapper json;

    public StubLlmClient(JsonMapper json) {
        this.json = json;
    }

    @Override
    public String providerName() {
        return "stub";
    }

    @Override
    public String complete(List<LlmMessage> messages, int maxTokens, double temperature, LlmCallContext context) {
        String prompt = messages.isEmpty() ? "" : messages.get(messages.size() - 1).content();
        context.listener().onProcessing("stub_agent", "stub_agent processing -> " + prompt, "~0.0s");
        ObjectNode result = json.createObjectNode();
        result.put("content", "[stub] " + prompt);
        result.put("html", "<!DOCTYPE html><html><body><div class=\"stub\">{{ nama }} - {{ segmen }}</div></body></html>");
        result.putObject("card").put("title", "Stub card").put("description", prompt);
        result.put("query", STUB_QUERY);
        return json.writeValueAsString(result);
    }
}
