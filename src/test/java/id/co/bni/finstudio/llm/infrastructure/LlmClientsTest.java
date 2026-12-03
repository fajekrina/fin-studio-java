package id.co.bni.finstudio.llm.infrastructure;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import id.co.bni.finstudio.common.config.FinStudioProperties;
import id.co.bni.finstudio.common.error.TypedException;
import id.co.bni.finstudio.llm.port.LlmCallContext;
import id.co.bni.finstudio.llm.port.LlmMessage;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Client LLM terhadap WireMock. */
class LlmClientsTest {

    static WireMockServer server;
    final JsonMapper json = JsonMapper.builder().build();
    final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    final List<LlmMessage> messages = List.of(new LlmMessage("system", "sys"), new LlmMessage("user", "halo"));

    @BeforeAll
    static void start() {
        server = new WireMockServer(WireMockConfiguration.options().dynamicPort());
        server.start();
    }

    @AfterAll
    static void stop() {
        server.stop();
    }

    @BeforeEach
    void reset() {
        server.resetAll();
    }

    private FinStudioProperties.Gemini gemini(Duration apiTimeout) {
        return new FinStudioProperties.Gemini(server.baseUrl(), "app", "u", Duration.ofSeconds(2), apiTimeout, false);
    }

    private OpenAiCompatibleClient groq() {
        OpenAiCompatibleClient client = new OpenAiCompatibleClient("groq", "Groq", server.baseUrl(), "k", "m",
                Duration.ofSeconds(2), http, json);
        client.setRetryBaseDelay(Duration.ofMillis(5));
        return client;
    }

    private JsonNode parse(String s) {
        return json.readTree(s);
    }

    // ----------------------------------------------------------------- Groq

    @Test
    void groqReturnsContent() {
        server.stubFor(post(urlEqualTo("/chat/completions")).willReturn(aResponse()
                .withBody("{\"choices\":[{\"message\":{\"content\":\"hasil\"}}]}")));
        assertThat(groq().complete(messages, 10, 0.7, LlmCallContext.empty())).isEqualTo("hasil");
    }

    @Test
    void groqEmptyResponseIsValueError() {
        server.stubFor(post(urlEqualTo("/chat/completions")).willReturn(aResponse()
                .withBody("{\"choices\":[{\"message\":{\"content\":\"\"}}]}")));
        assertThatThrownBy(() -> groq().complete(messages, 10, 0.7, LlmCallContext.empty()))
                .isInstanceOf(TypedException.class).hasMessage("Empty response from Groq API")
                .extracting(e -> ((TypedException) e).errorType()).isEqualTo("ValueError");
    }

    @Test
    void groqRetries5xxThenSucceeds() {
        server.stubFor(post(urlEqualTo("/chat/completions")).inScenario("r").whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(503)).willSetStateTo("ok"));
        server.stubFor(post(urlEqualTo("/chat/completions")).inScenario("r").whenScenarioStateIs("ok")
                .willReturn(aResponse().withBody("{\"choices\":[{\"message\":{\"content\":\"pulih\"}}]}")));
        assertThat(groq().complete(messages, 10, 0.7, LlmCallContext.empty())).isEqualTo("pulih");
    }

    @Test
    void groqBadRequestIsNotRetried() {
        server.stubFor(post(urlEqualTo("/chat/completions")).willReturn(aResponse().withStatus(400).withBody("{}")));
        assertThatThrownBy(() -> groq().complete(messages, 10, 0.7, LlmCallContext.empty()))
                .extracting(e -> ((TypedException) e).errorType()).isEqualTo("BadRequestError");
        server.verify(1, postRequestedFor(urlEqualTo("/chat/completions")));
    }

    // ----------------------------------------------------------- Gemini REST

    private void stubSessions(String id) {
        server.stubFor(post(urlEqualTo("/apps/app/users/u/sessions")).willReturn(aResponse().withBody("{\"id\":\"" + id + "\"}")));
    }

    @Test
    void geminiRestParsesLastResponseText() {
        stubSessions("s1");
        server.stubFor(post(urlEqualTo("/run")).willReturn(aResponse().withBody(
                "[{\"content\":{\"parts\":[{\"text\":\"ignored\"}]}},"
                        + "{\"content\":{\"parts\":[{\"text\":\"{\\\"llm_response\\\":\\\"ok\\\",\\\"card\\\":{}}\"}]}}]")));
        LlmCallContext ctx = LlmCallContext.empty();
        JsonNode result = parse(new GeminiAgentClient(gemini(Duration.ofSeconds(2)), http, json)
                .complete(messages, 1, 0.1, ctx));
        assertThat(result.get("content").asString()).isEqualTo("ok");
        assertThat(result.get("card").isObject()).isTrue(); // REST: {} dipertahankan (tanpa `or None`)
        assertThat(ctx.sessionId()).isEqualTo("s1");
    }

    @Test
    void geminiRestInvalidSessionIsRecreated() {
        server.stubFor(get(urlEqualTo("/apps/app/users/u/sessions/old")).willReturn(aResponse().withStatus(404)));
        stubSessions("new");
        server.stubFor(post(urlEqualTo("/run")).willReturn(aResponse().withBody("[]")));
        LlmCallContext ctx = new LlmCallContext("old", null);
        JsonNode result = parse(new GeminiAgentClient(gemini(Duration.ofSeconds(2)), http, json)
                .complete(messages, 1, 0.1, ctx));
        assertThat(result.get("content").asString()).isEqualTo("No response received");
        assertThat(ctx.sessionId()).isEqualTo("new");
    }

    @Test
    void geminiRestTimeoutRetriesTwiceWithNewSession() {
        stubSessions("s");
        server.stubFor(post(urlEqualTo("/run")).willReturn(aResponse().withFixedDelay(1500).withBody("[]")));
        GeminiAgentClient client = new GeminiAgentClient(gemini(Duration.ofMillis(300)), http, json);
        client.setRetryBaseDelay(Duration.ofMillis(5));
        JsonNode result = parse(client.complete(messages, 1, 0.1, LlmCallContext.empty()));
        assertThat(result.get("content").asString())
                .isEqualTo("Gemini API is taking too long to respond (0s timeout). Please try again later.");
        assertThat(result.get("error").asString()).isEqualTo("timeout");
        server.verify(3, postRequestedFor(urlEqualTo("/run")));
        server.verify(3, postRequestedFor(urlEqualTo("/apps/app/users/u/sessions")));
    }

    @Test
    void geminiRestNon200IsReturnedAsContent() {
        stubSessions("s");
        server.stubFor(post(urlEqualTo("/run")).willReturn(aResponse().withStatus(500).withBody("boom")));
        JsonNode result = parse(new GeminiAgentClient(gemini(Duration.ofSeconds(2)), http, json)
                .complete(messages, 1, 0.1, LlmCallContext.empty()));
        assertThat(result.get("content").asString()).startsWith("Gemini API error: 500 - boom (took ");
        assertThat(result.get("error_details").get("status_code").asInt()).isEqualTo(500);
    }

    @Test
    void geminiSessionCreateFailurePropagates() {
        server.stubFor(post(urlEqualTo("/apps/app/users/u/sessions")).willReturn(aResponse().withStatus(500)));
        assertThatThrownBy(() -> new GeminiAgentClient(gemini(Duration.ofSeconds(2)), http, json)
                .complete(messages, 1, 0.1, LlmCallContext.empty()))
                .isInstanceOf(TypedException.class).hasMessage("Failed to create session: 500");
    }

    // ------------------------------------------------------------ Gemini SSE

    @Test
    void geminiSseIdleTimeout() {
        stubSessions("s");
        server.stubFor(post(urlEqualTo("/run_sse")).willReturn(aResponse()
                .withHeader("Content-Type", "text/event-stream")
                .withChunkedDribbleDelay(2, 2000)
                .withBody("data: {\"a\":1}\n\n")));
        JsonNode result = parse(new GeminiAgentSseClient(gemini(Duration.ofMillis(400)), http, json)
                .complete(messages, 1, 0.1, LlmCallContext.empty()));
        assertThat(result.get("error").asString()).isEqualTo("timeout");
        assertThat(result.get("content").asString()).startsWith("Gemini SSE API timeout after 0 seconds.");
    }

    @Test
    void geminiSseNoChunks() {
        stubSessions("s");
        server.stubFor(post(urlEqualTo("/run_sse")).willReturn(aResponse().withBody("event: ping\n\n")));
        JsonNode result = parse(new GeminiAgentSseClient(gemini(Duration.ofSeconds(2)), http, json)
                .complete(messages, 1, 0.1, LlmCallContext.empty()));
        assertThat(result.get("content").asString()).isEqualTo("No response received");
    }
}
