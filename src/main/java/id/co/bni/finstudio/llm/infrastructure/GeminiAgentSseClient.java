package id.co.bni.finstudio.llm.infrastructure;

import id.co.bni.finstudio.common.config.FinStudioProperties;
import id.co.bni.finstudio.llm.port.LlmCallContext;
import id.co.bni.finstudio.llm.port.LlmMessage;
import id.co.bni.finstudio.llm.port.ProcessingListener;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Setara {@code gateways/llm/gemini_sse_client.py} ({@code POST /run_sse}). Setiap baris {@code data: {json}}
 * dikumpulkan; part {@code functionCall}/{@code functionResponse} memicu event processing; hasil akhir diambil dari
 * chunk terakhir. Stream putus setelah ada chunk tetap diproses (toleransi seperti Python).
 */
public class GeminiAgentSseClient extends GeminiAgentSupport {

    private static final Logger log = LoggerFactory.getLogger(GeminiAgentSseClient.class);

    public GeminiAgentSseClient(FinStudioProperties.Gemini config, HttpClient http, JsonMapper json) {
        super(config, http, json);
    }

    @Override
    protected Duration sessionCheckTimeout() {
        return config.sessionTimeout();
    }

    @Override
    public String complete(List<LlmMessage> messages, int maxTokens, double temperature, LlmCallContext context) {
        String sessionId = ensureSession(context);
        ObjectNode body = runBody(sessionId, messages);
        long apiTimeoutSeconds = config.apiTimeout().toSeconds();
        long start = System.nanoTime();
        try {
            log.info("Calling Gemini API /run_sse endpoint session_id={} message_length={}", sessionId,
                    lastMessage(messages).length());
            HttpRequest request = HttpRequest.newBuilder(URI.create(config.baseUrl() + "/run_sse"))
                    .timeout(config.apiTimeout())
                    .header("Content-Type", "application/json")
                    .header("Accept", "text/event-stream")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                    .build();
            HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());

            if (response.statusCode() != 200) {
                String errorText;
                try (InputStream in = response.body()) {
                    errorText = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                }
                double elapsed = PyFormat.secondsSince(start);
                String error = "Gemini API error: " + response.statusCode() + " - " + errorText + " (took "
                        + PyFormat.round(elapsed, 2) + "s)";
                log.error(error);
                ObjectNode result = simpleResult(error);
                result.put("error", "api_error");
                ObjectNode details = result.putObject("error_details");
                details.put("status_code", response.statusCode());
                details.put("elapsed_time_seconds", Double.parseDouble(PyFormat.round(elapsed, 2)));
                details.put("timeout_seconds", apiTimeoutSeconds);
                return json.writeValueAsString(result);
            }

            List<JsonNode> chunks = new ArrayList<>();
            InputStream stream = response.body();
            try (IdleWatchdog watchdog = new IdleWatchdog(stream, config.apiTimeout());
                    BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                try {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        watchdog.touch();
                        handleLine(line.strip(), chunks, context.listener(), start);
                    }
                } catch (IOException e) {
                    if (watchdog.timedOut()) {
                        throw new HttpTimeoutException("read timed out");
                    }
                    String streamError = "Stream interrupted after " + PyFormat.round(PyFormat.secondsSince(start), 2)
                            + "s: " + e.getClass().getSimpleName() + " - " + message(e);
                    log.warn("{} chunks_received={}", streamError, chunks.size());
                    if (chunks.isEmpty()) {
                        throw e;
                    }
                }
                if (watchdog.timedOut() && chunks.isEmpty()) {
                    throw new HttpTimeoutException("read timed out");
                }
            }
            log.info("Gemini SSE stream completed chunks_received={} elapsed_time_seconds={}", chunks.size(),
                    PyFormat.round(PyFormat.secondsSince(start), 2));

            if (chunks.isEmpty()) {
                return json.writeValueAsString(simpleResult("No response received"));
            }
            return json.writeValueAsString(parseFinal(chunks.get(chunks.size() - 1)));
        } catch (HttpTimeoutException e) {
            String error = "Gemini SSE API timeout after " + apiTimeoutSeconds + " seconds. Error: " + message(e);
            log.error(error);
            ObjectNode result = simpleResult(error);
            result.put("error", "timeout");
            return json.writeValueAsString(result);
        } catch (IOException e) {
            String error = "Request error: " + e.getClass().getSimpleName() + " - " + message(e);
            log.error(error);
            ObjectNode result = simpleResult(error);
            result.put("error", "request_error");
            return json.writeValueAsString(result);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            ObjectNode result = simpleResult("Unexpected error: InterruptedException - interrupted");
            result.put("error", "unexpected_error");
            return json.writeValueAsString(result);
        } catch (RuntimeException e) {
            String error = "Unexpected error: " + e.getClass().getSimpleName() + " - " + message(e);
            log.error(error, e);
            ObjectNode result = simpleResult(error);
            result.put("error", "unexpected_error");
            return json.writeValueAsString(result);
        }
    }

    private void handleLine(String line, List<JsonNode> chunks, ProcessingListener listener, long start) {
        if (!line.startsWith("data: ")) {
            return;
        }
        String data = line.substring(6);
        if (data.isEmpty() || data.equals("[DONE]")) {
            return;
        }
        JsonNode chunk;
        try {
            chunk = json.readTree(data);
        } catch (JacksonException e) {
            log.warn("Failed to parse SSE chunk: {}, error: {}", data, e.getOriginalMessage());
            return;
        }
        chunks.add(chunk);
        JsonNode parts = chunk.path("content").path("parts");
        if (!parts.isArray()) {
            return;
        }
        for (JsonNode part : parts) {
            if (part.has("functionCall")) {
                JsonNode call = part.get("functionCall");
                String agent = call.has("name") ? pyStr(call.get("name")) : "unknown_agent";
                JsonNode requestText = call.path("args").get("request");
                String content = pyTruthy(requestText) ? agent + " processing -> " + pyStr(requestText)
                        : agent + " processing...";
                emit(listener, agent, content, start);
            } else if (part.has("functionResponse")) {
                JsonNode functionResponse = part.get("functionResponse");
                String agent = functionResponse.has("name") ? pyStr(functionResponse.get("name")) : "unknown_agent";
                JsonNode responseData = functionResponse.path("response");
                JsonNode llmResponse = responseData.get("llm_response");
                JsonNode result = responseData.get("result");
                String content;
                if (pyTruthy(llmResponse)) {
                    content = "..." + pyStr(llmResponse);
                } else if (pyTruthy(result)) {
                    content = "..." + pyStr(result);
                } else {
                    content = agent + " completed";
                }
                emit(listener, agent, content, start);
            }
        }
    }

    private static void emit(ProcessingListener listener, String agent, String content, long start) {
        try {
            listener.onProcessing(agent, content, "~" + PyFormat.round(PyFormat.secondsSince(start), 1) + "s");
        } catch (RuntimeException e) {
            log.error("Error emitting processing event: {}", e.getMessage());
        }
    }

    /** Field kosong (falsy) menjadi null: {@code parsed.get("html") or None}. */
    private ObjectNode parseFinal(JsonNode last) {
        String text = extractText(last);
        try {
            if (text == null) {
                throw new IllegalArgumentException("missing content.parts[0].text");
            }
            JsonNode parsed = json.readTree(text);
            if (!parsed.isObject()) {
                throw new IllegalArgumentException("text is not a JSON object");
            }
            JsonNode content = parsed.has("text") ? parsed.get("text")
                    : parsed.has("llm_response") ? parsed.get("llm_response")
                    : json.getNodeFactory().stringNode("Widget generated");
            return resultJson(content, truthyOrNull(parsed.get("html")), truthyOrNull(parsed.get("card")),
                    truthyOrNull(parsed.get("query")));
        } catch (RuntimeException e) {
            log.warn("Failed to parse Gemini SSE response as JSON: {}", e.getMessage());
            return simpleResult(text != null ? text : "Failed to parse response");
        }
    }

    private static JsonNode truthyOrNull(JsonNode node) {
        return pyTruthy(node) ? node : null;
    }
}
