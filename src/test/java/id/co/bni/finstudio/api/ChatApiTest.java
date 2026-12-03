package id.co.bni.finstudio.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import id.co.bni.finstudio.chat.domain.ChatMessage;
import id.co.bni.finstudio.chat.domain.ChatMessageRepository;
import id.co.bni.finstudio.widget.domain.WidgetRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Chat dengan provider Groq (WireMock): chat REST, riwayat, SSE, dan semantik transaksi. */
class ChatApiTest extends ApiTestSupport {

    @Autowired ChatMessageRepository messages;
    @Autowired WidgetRepository widgets;

    private static String groqReply(String innerJson) {
        String escaped = innerJson.replace("\\", "\\\\").replace("\"", "\\\"");
        return "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"" + escaped + "\"}}]}";
    }

    private void stubGroq(String innerJson) {
        LLM.stubFor(post(urlEqualTo("/chat/completions"))
                .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody(groqReply(innerJson))));
    }

    @Test
    void createWidgetAndSendSavesWidgetAndTwoMessages() throws Exception {
        stubGroq("{\"content\":\"Ini widgetnya\",\"html\":\"<div>x</div>\",\"card\":{\"title\":\"T\"},\"query\":null}");
        String body = mvc.perform(MockMvcRequestBuilders.post("/api/chat/widgets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Create a card showing @transaction_amount untuk nasabah 🎉 prioritas\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.content").value("Ini widgetnya"))
                .andExpect(jsonPath("$.html").value("<div>x</div>"))
                .andExpect(jsonPath("$.card.title").value("T"))
                .andExpect(jsonPath("$.query").value((Object) null))
                .andExpect(jsonPath("$.llm_provider").value("groq"))
                .andReturn().getResponse().getContentAsString();
        String widgetId = JsonPath.read(body, "$.widget_id");

        var widget = widgets.findById(widgetId).orElseThrow();
        assertThat(widget.getName()).isEqualTo("Widget Create a card showing @transac...");
        assertThat(widget.getDescription()).endsWith("🎉 prioritas");
        assertThat(widget.getStatus()).isEqualTo("draft");

        List<ChatMessage> saved = messages.findByWidgetIdOrderByCreatedAtAsc(widgetId);
        assertThat(saved).extracting(ChatMessage::getRole).containsExactly("user", "assistant");
        assertThat(saved.get(1).getMetadata()).containsEntry("html", "<div>x</div>").containsKeys("card", "query");
        assertThat(saved.get(1).getCreatedAt()).isAfter(saved.get(0).getCreatedAt());

        // max_tokens dari GROQ: prompt mengandung keyword HTML -> mode widget (4096)
        LLM.verify(postRequestedFor(urlEqualTo("/chat/completions"))
                .withHeader("Authorization", equalTo("Bearer test-key"))
                .withRequestBody(matchingJsonPath("$.max_tokens", equalTo("4096")))
                .withRequestBody(matchingJsonPath("$.messages[0].role", equalTo("system"))));
    }

    @Test
    void historyKeepsHtmlOnlyOnLatestMessage() throws Exception {
        stubGroq("{\"content\":\"v1\",\"html\":\"<p>1</p>\",\"query\":\"q1\"}");
        String widgetId = JsonPath.read(mvc.perform(MockMvcRequestBuilders.post("/api/chat/widgets")
                .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"build page\"}"))
                .andReturn().getResponse().getContentAsString(), "$.widget_id");
        stubGroq("{\"content\":\"v2\",\"html\":\"<p>2</p>\",\"query\":null}");
        mvc.perform(MockMvcRequestBuilders.post("/api/chat/widgets/" + widgetId + "/send")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"build again\"}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/chat/widgets/" + widgetId + "/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.widget_id").value(widgetId))
                .andExpect(jsonPath("$.messages.length()").value(4))
                .andExpect(jsonPath("$.messages[0].metadata").isEmpty())
                .andExpect(jsonPath("$.messages[1].metadata.html").value((Object) null))
                .andExpect(jsonPath("$.messages[1].metadata.query").value("q1"))
                .andExpect(jsonPath("$.messages[3].metadata.html").value("<p>2</p>"))
                .andExpect(jsonPath("$.messages[3].metadata.query").value((Object) null));

        String messageId = JsonPath.read(mvc.perform(get("/api/chat/widgets/" + widgetId + "/history"))
                .andReturn().getResponse().getContentAsString(), "$.messages[0].message_id");
        mvc.perform(get("/api/chat/messages/" + messageId)).andExpect(jsonPath("$.role").value("user"));
        mvc.perform(get("/api/chat/messages/nope"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Message not found"));

        mvc.perform(delete("/api/chat/widgets/" + widgetId + "/history")).andExpect(status().isNoContent());
        assertThat(messages.findByWidgetIdOrderByCreatedAtAsc(widgetId)).isEmpty();
    }

    @Test
    void llmFailureSavesNothing() throws Exception {
        LLM.stubFor(post(urlEqualTo("/chat/completions"))
                .willReturn(aResponse().withStatus(401).withBody("{\"error\":{\"message\":\"bad key\"}}")));
        long widgetsBefore = widgets.count();
        long messagesBefore = messages.count();
        mvc.perform(MockMvcRequestBuilders.post("/api/chat/widgets").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"hello\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("Internal server error"));
        assertThat(widgets.count()).isEqualTo(widgetsBefore);
        assertThat(messages.count()).isEqualTo(messagesBefore);
    }

    @Test
    void sendToUnknownWidgetIs500() throws Exception {
        mvc.perform(MockMvcRequestBuilders.post("/api/chat/widgets/nope/send").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"hi\"}"))
                .andExpect(status().isInternalServerError());
    }

    @Test
    void parseMentionsUsesQueryParam() throws Exception {
        mvc.perform(MockMvcRequestBuilders.post("/api/chat/parse-mentions").param("content", "Show @User_Name dan @x"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.original").value("Show @User_Name dan @x"))
                .andExpect(jsonPath("$.highlighted").value("Show @User_Name dan **@x**"))
                .andExpect(jsonPath("$.mentions[0]").value("user_name"))
                .andExpect(jsonPath("$.mentions_count").value(2));
        mvc.perform(MockMvcRequestBuilders.post("/api/chat/parse-mentions"))
                .andExpect(status().is(422)).andExpect(jsonPath("$.detail[0].loc[1]").value("content"));
    }

    @Test
    void sseWithGroqSendsResponseThenDone() throws Exception {
        stubGroq("{\"content\":\"halo\",\"html\":null,\"query\":null}");
        MvcResult started = mvc.perform(MockMvcRequestBuilders.post("/api/chat-sse/widgets")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"apa kabar\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();
        String stream = mvc.perform(asyncDispatch(started))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Accel-Buffering", "no"))
                .andExpect(header().string("Cache-Control", "no-cache"))
                .andReturn().getResponse().getContentAsString();
        assertThat(stream).startsWith("data: {\"type\":\"response\",\"content\":\"halo\",\"html\":null,\"card\":null,"
                + "\"query\":null,\"widget_id\":\"");
        assertThat(stream).endsWith("\"llm_provider\":\"groq\",\"processing\":false}\n\ndata: [DONE]\n\n");
    }

    /** Oracle menyimpan "" sebagai NULL (chat_messages.content NOT NULL): ditolak 422 sebelum LLM dipanggil. */
    @Test
    void emptyContentIsRejectedBeforeCallingLlm() throws Exception {
        mvc.perform(MockMvcRequestBuilders.post("/api/chat/widgets")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"\"}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail[0].loc[0]").value("body"))
                .andExpect(jsonPath("$.detail[0].loc[1]").value("content"))
                .andExpect(jsonPath("$.detail[0].type").value("string_too_short"))
                .andExpect(jsonPath("$.detail[0].msg").value("String should have at least 1 character"));
        LLM.verify(0, postRequestedFor(urlEqualTo("/chat/completions")));
    }

    /** Jawaban LLM dengan content "" diperlakukan sebagai error LLM; tidak ada widget/pesan yang tersimpan. */
    @Test
    void emptyLlmContentIsAnErrorAndNothingIsSaved() throws Exception {
        stubGroq("{\"content\":\"\",\"html\":null,\"query\":null}");
        long messagesBefore = messages.count();
        long widgetsBefore = widgets.count();
        MvcResult started = mvc.perform(MockMvcRequestBuilders.post("/api/chat-sse/widgets")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"apa kabar\"}"))
                .andExpect(request().asyncStarted()).andReturn();
        String stream = mvc.perform(asyncDispatch(started)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat(stream).isEqualTo("data: {\"error\":\"LLM returned empty content\",\"type\":\"ValueError\"}\n\n");
        assertThat(messages.count()).isEqualTo(messagesBefore);
        assertThat(widgets.count()).isEqualTo(widgetsBefore);
    }

    @Test
    void sseErrorEventHasNoDone() throws Exception {
        MvcResult started = mvc.perform(MockMvcRequestBuilders.post("/api/chat-sse/widgets/nope/send")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"hi\"}"))
                .andExpect(request().asyncStarted()).andReturn();
        String stream = mvc.perform(asyncDispatch(started)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat(stream).isEqualTo("data: {\"error\":\"Widget nope not found\",\"type\":\"ValueError\"}\n\n");
    }
}
