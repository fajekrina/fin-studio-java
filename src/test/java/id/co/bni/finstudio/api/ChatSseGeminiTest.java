package id.co.bni.finstudio.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.co.bni.finstudio.widget.domain.Widget;
import id.co.bni.finstudio.widget.domain.WidgetRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Chat dengan provider Gemini SSE (WireMock): event processing, session id disimpan ke widget. */
class ChatSseGeminiTest extends ApiTestSupport {

    @DynamicPropertySource
    static void gemini(DynamicPropertyRegistry registry) {
        registry.add("fin-studio.llm-provider", () -> "gemini");
        registry.add("fin-studio.gemini.base-url", LLM::baseUrl);
        registry.add("fin-studio.gemini.app-name", () -> "pfm");
        registry.add("fin-studio.gemini.user-id", () -> "u1");
        registry.add("fin-studio.gemini.use-sse", () -> "true");
    }

    @Autowired WidgetRepository widgets;

    private static final String STREAM = String.join("\n",
            "data: {\"content\":{\"parts\":[{\"functionCall\":{\"name\":\"query_generator_agent\","
                    + "\"args\":{\"request\":\"has_multicurrency = TRUE\"}}}]}}",
            "",
            "data: {\"content\":{\"parts\":[{\"functionResponse\":{\"name\":\"query_generator_agent\","
                    + "\"response\":{\"result\":\"SELECT 1\"}}}]}}",
            "",
            "data: not-json",
            "",
            "data: {\"content\":{\"parts\":[{\"text\":\"{\\\"text\\\":\\\"Selesai\\\",\\\"html\\\":\\\"<b>x</b>\\\","
                    + "\\\"card\\\":{},\\\"query\\\":\\\"\\\"}\"}]}}",
            "",
            "data: [DONE]",
            "");

    @Test
    void streamsProcessingEventsThenResponse() throws Exception {
        LLM.stubFor(post(urlEqualTo("/apps/pfm/users/u1/sessions"))
                .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("{\"id\":\"sess-123\"}")));
        LLM.stubFor(post(urlEqualTo("/run_sse"))
                .willReturn(aResponse().withHeader("Content-Type", "text/event-stream").withBody(STREAM)));

        MvcResult started = mvc.perform(MockMvcRequestBuilders.post("/api/chat-sse/widgets")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"buat widget\"}"))
                .andExpect(request().asyncStarted()).andReturn();
        String stream = mvc.perform(asyncDispatch(started)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String[] events = stream.split("\n\n");
        assertThat(events).hasSize(4);
        assertThat(events[0]).startsWith("data: {\"type\":\"processing\","
                + "\"content\":\"...query_generator_agent processing -> has_multicurrency = TRUE\","
                + "\"html\":null,\"query\":null,\"card\":null,\"processing\":true,\"processing_time\":\"~");
        assertThat(events[1]).contains("\"content\":\"......SELECT 1\"");
        // card {} dan query "" adalah falsy -> null (perilaku `or None` Python SSE client)
        assertThat(events[2]).startsWith("data: {\"type\":\"response\",\"content\":\"Selesai\",\"html\":\"<b>x</b>\","
                + "\"card\":null,\"query\":null,\"widget_id\":\"");
        assertThat(events[2]).contains("\"llm_provider\":\"gemini\"");
        assertThat(events[3]).isEqualTo("data: [DONE]");

        String widgetId = events[2].replaceAll(".*\"widget_id\":\"([^\"]+)\".*", "$1");
        Widget widget = widgets.findById(widgetId).orElseThrow();
        assertThat(widget.getGeminiSessionId()).isEqualTo("sess-123");

        LLM.verify(postRequestedFor(urlEqualTo("/run_sse"))
                .withRequestBody(matchingJsonPath("$.appName", equalTo("pfm")))
                .withRequestBody(matchingJsonPath("$.sessionId", equalTo("sess-123")))
                .withRequestBody(matchingJsonPath("$.newMessage.parts[0].text", equalTo("buat widget"))));
    }

    @Test
    void geminiApiErrorBecomesAssistantContent() throws Exception {
        LLM.stubFor(post(urlEqualTo("/apps/pfm/users/u1/sessions"))
                .willReturn(aResponse().withBody("{\"id\":\"sess-err\"}")));
        LLM.stubFor(post(urlEqualTo("/run_sse")).willReturn(aResponse().withStatus(503).withBody("busy")));

        MvcResult started = mvc.perform(MockMvcRequestBuilders.post("/api/chat-sse/widgets")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"halo\"}"))
                .andExpect(request().asyncStarted()).andReturn();
        String stream = mvc.perform(asyncDispatch(started)).andReturn().getResponse().getContentAsString();
        // Sama seperti Python: error Gemini dikembalikan sebagai content, bukan event error
        assertThat(stream).contains("\"type\":\"response\",\"content\":\"Gemini API error: 503 - busy (took ");
        assertThat(stream).endsWith("data: [DONE]\n\n");
    }
}
