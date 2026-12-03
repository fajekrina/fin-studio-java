package id.co.bni.finstudio.llm.infrastructure;

import id.co.bni.finstudio.common.config.FinStudioProperties;
import id.co.bni.finstudio.common.error.TypedException;
import id.co.bni.finstudio.llm.port.LlmCallContext;
import id.co.bni.finstudio.llm.port.LlmClient;
import id.co.bni.finstudio.llm.port.LlmMessage;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Logika bersama client Gemini agent (ADK): session, body request, dan bentuk JSON hasil/error. */
abstract class GeminiAgentSupport implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiAgentSupport.class);

    protected final FinStudioProperties.Gemini config;
    protected final HttpClient http;
    protected final JsonMapper json;

    GeminiAgentSupport(FinStudioProperties.Gemini config, HttpClient http, JsonMapper json) {
        this.config = config;
        this.http = http;
        this.json = json;
    }

    @Override
    public String providerName() {
        return "gemini";
    }

    @Override
    public boolean supportsSessions() {
        return true;
    }

    /** Timeout cek validitas session: REST = 10 s (hardcoded di Python), SSE = SESSION_TIMEOUT. */
    protected abstract Duration sessionCheckTimeout();

    @Override
    public String ensureSession(LlmCallContext context) {
        String existing = context.sessionId();
        if (existing != null && !existing.isEmpty()) {
            if (isSessionValid(existing)) {
                return existing;
            }
            log.info("Session {} is no longer valid, creating new one", existing);
            context.sessionId(null);
        }
        String created = createSession();
        context.sessionId(created);
        return created;
    }

    private String sessionsUrl() {
        return config.baseUrl() + "/apps/" + config.appName() + "/users/" + config.userId() + "/sessions";
    }

    String createSession() {
        HttpRequest request = HttpRequest.newBuilder(URI.create(sessionsUrl()))
                .timeout(config.sessionTimeout())
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.error("Failed to create Gemini session: {} - {}", response.statusCode(), response.body());
                throw new TypedException("Exception", "Failed to create session: " + response.statusCode());
            }
            JsonNode id = json.readTree(response.body()).get("id");
            if (id == null) {
                throw new TypedException("KeyError", "'id'");
            }
            String sessionId = id.asString();
            log.info("Created new Gemini session session_id={} app_name={} user_id={}", sessionId,
                    config.appName(), config.userId());
            return sessionId;
        } catch (HttpConnectTimeoutException e) {
            log.error("Timeout creating Gemini session (after {}s): {}", config.sessionTimeout().toSeconds(), e.toString());
            throw new TypedException("ConnectTimeout", message(e), e);
        } catch (HttpTimeoutException e) {
            log.error("Timeout creating Gemini session (after {}s): {}", config.sessionTimeout().toSeconds(), e.toString());
            throw new TypedException("ReadTimeout", message(e), e);
        } catch (IOException e) {
            log.error("Error creating Gemini session: {}", e.toString());
            throw new TypedException("ConnectError", message(e), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TypedException("CancelledError", "Interrupted while creating session", e);
        }
    }

    boolean isSessionValid(String sessionId) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(sessionsUrl() + "/" + sessionId))
                .timeout(sessionCheckTimeout())
                .GET()
                .build();
        try {
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status != 200) {
                log.warn("Session {} is invalid: {}", sessionId, status);
            }
            return status == 200;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            log.warn("Error checking session validity: {}", e.toString());
            return false;
        }
    }

    /** Body request ADK (camelCase). Hanya pesan terakhir yang dikirim, seperti Python. */
    ObjectNode runBody(String sessionId, List<LlmMessage> messages) {
        ObjectNode body = json.createObjectNode();
        body.put("appName", config.appName());
        body.put("userId", config.userId());
        body.put("sessionId", sessionId);
        ObjectNode newMessage = body.putObject("newMessage");
        newMessage.put("role", "user");
        newMessage.putArray("parts").addObject().put("text", lastMessage(messages));
        body.put("streaming", false);
        body.putObject("stateDelta");
        return body;
    }

    static String lastMessage(List<LlmMessage> messages) {
        return messages.isEmpty() ? "" : messages.get(messages.size() - 1).content();
    }

    /** JSON hasil standar {content, html, card, query} (+ field error opsional), seperti json.dumps Python. */
    ObjectNode resultJson(JsonNode content, JsonNode html, JsonNode card, JsonNode query) {
        ObjectNode result = json.createObjectNode();
        result.set("content", content);
        result.set("html", orNull(html));
        result.set("card", orNull(card));
        result.set("query", orNull(query));
        return result;
    }

    ObjectNode simpleResult(String content) {
        return resultJson(json.getNodeFactory().stringNode(content), null, null, null);
    }

    JsonNode orNull(JsonNode node) {
        return node == null ? json.getNodeFactory().nullNode() : node;
    }

    /** Ekstrak {@code content.parts[0].text} dari satu event/elemen respons ADK; null jika tidak ada. */
    static String extractText(JsonNode lastResponse) {
        JsonNode text = lastResponse.path("content").path("parts").path(0).path("text");
        return text.isString() ? text.asString() : null;
    }

    static String message(Throwable e) {
        return e.getMessage() != null ? e.getMessage() : "";
    }

    /** {@code str(x)} Python untuk nilai JSON yang ditampilkan di teks event. */
    static String pyStr(JsonNode node) {
        if (node == null || node.isNull()) {
            return "None";
        }
        if (node.isString()) {
            return node.asString();
        }
        if (node.isBoolean()) {
            return node.asBoolean() ? "True" : "False";
        }
        return node.toString();
    }

    /** Truthiness Python untuk nilai JSON: null, "", 0, false, {}, [] = false. */
    static boolean pyTruthy(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return false;
        }
        if (node.isString()) {
            return !node.asString().isEmpty();
        }
        if (node.isBoolean()) {
            return node.asBoolean();
        }
        if (node.isNumber()) {
            return node.asDouble() != 0.0;
        }
        if (node.isContainer()) {
            return !node.isEmpty();
        }
        return true;
    }
}
