package id.co.bni.finstudio.llm.infrastructure;

import id.co.bni.finstudio.common.config.FinStudioProperties;
import id.co.bni.finstudio.llm.port.LlmCallContext;
import id.co.bni.finstudio.llm.port.LlmMessage;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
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

/**
 * Setara {@code gateways/llm/gemini_client.py} (REST {@code POST /run}).
 * Timeout di-retry 2x (delay 2 s lalu 4 s) dengan session baru; error lain dikembalikan sebagai
 * JSON {@code {"content": "<pesan error>", ...}}, bukan exception (perilaku Python).
 */
public class GeminiAgentClient extends GeminiAgentSupport {

    private static final Logger log = LoggerFactory.getLogger(GeminiAgentClient.class);
    private static final int MAX_RETRIES = 2;

    private Duration retryBaseDelay = Duration.ofSeconds(2);

    public GeminiAgentClient(FinStudioProperties.Gemini config, HttpClient http, JsonMapper json) {
        super(config, http, json);
    }

    /** Untuk test: percepat backoff retry. */
    public void setRetryBaseDelay(Duration retryBaseDelay) {
        this.retryBaseDelay = retryBaseDelay;
    }

    @Override
    protected Duration sessionCheckTimeout() {
        return Duration.ofSeconds(10);
    }

    @Override
    public String complete(List<LlmMessage> messages, int maxTokens, double temperature, LlmCallContext context) {
        String sessionId = ensureSession(context);
        ObjectNode body = runBody(sessionId, messages);
        long apiTimeoutSeconds = config.apiTimeout().toSeconds();

        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            try {
                long start = System.nanoTime();
                log.info("Calling Gemini API /run endpoint session_id={} attempt={} message_length={}",
                        sessionId, attempt + 1, lastMessage(messages).length());
                HttpRequest request = HttpRequest.newBuilder(URI.create(config.baseUrl() + "/run"))
                        .timeout(config.apiTimeout())
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                        .build();
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                double elapsed = PyFormat.secondsSince(start);
                log.info("Gemini API response received status_code={} elapsed_time_seconds={}",
                        response.statusCode(), PyFormat.round(elapsed, 2));

                if (response.statusCode() != 200) {
                    String error = "Gemini API error: " + response.statusCode() + " - " + response.body()
                            + " (took " + PyFormat.round(elapsed, 2) + "s)";
                    log.error(error);
                    ObjectNode result = simpleResult(error);
                    result.put("error", "api_error");
                    ObjectNode details = result.putObject("error_details");
                    details.put("status_code", response.statusCode());
                    details.put("elapsed_time_seconds", Double.parseDouble(PyFormat.round(elapsed, 2)));
                    details.put("timeout_seconds", apiTimeoutSeconds);
                    return json.writeValueAsString(result);
                }
                return json.writeValueAsString(parseRunResponse(response.body()));
            } catch (HttpTimeoutException e) {
                String type = e instanceof java.net.http.HttpConnectTimeoutException ? "ConnectTimeout" : "ReadTimeout";
                if (attempt < MAX_RETRIES) {
                    Duration delay = retryBaseDelay.multipliedBy(1L << attempt);
                    log.warn("Gemini API {} (after {}s). Attempt {}/{}. Retrying in {}s...", type, apiTimeoutSeconds,
                            attempt + 1, MAX_RETRIES + 1, delay.toMillis() / 1000.0);
                    sleep(delay);
                    context.sessionId(null);
                    sessionId = ensureSession(context);
                    body.put("sessionId", sessionId);
                    continue;
                }
                log.error("Gemini API {} (after {}s). Max retries exceeded.", type, apiTimeoutSeconds);
                ObjectNode result = simpleResult("Gemini API is taking too long to respond (" + apiTimeoutSeconds
                        + "s timeout). Please try again later.");
                result.put("error", "timeout");
                result.put("error_type", type);
                return json.writeValueAsString(result);
            } catch (IOException e) {
                String error = "Request error: " + message(e);
                log.error(error);
                return json.writeValueAsString(simpleResult(error));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return json.writeValueAsString(simpleResult("Unexpected error: interrupted"));
            } catch (RuntimeException e) {
                String error = "Unexpected error: " + message(e);
                log.error(error, e);
                return json.writeValueAsString(simpleResult(error));
            }
        }
        return json.writeValueAsString(simpleResult("Failed to get response from Gemini API"));
    }

    /** Ambil elemen terakhir array respons, lalu {@code content.parts[0].text} yang berisi JSON. */
    private ObjectNode parseRunResponse(String responseBody) {
        JsonNode data = json.readTree(responseBody);
        if (data == null || data.isNull() || (data.isContainer() && data.isEmpty())) {
            return simpleResult("No response received");
        }
        if (!data.isArray()) {
            throw new IllegalStateException("unexpected response format");
        }
        JsonNode last = data.get(data.size() - 1);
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
            log.info("Successfully parsed Gemini response has_html={} has_query={}",
                    parsed.hasNonNull("html"), parsed.hasNonNull("query"));
            return resultJson(content, parsed.get("html"), parsed.get("card"), parsed.get("query"));
        } catch (RuntimeException e) {
            log.warn("Failed to parse Gemini response as JSON: {}", e.getMessage());
            return simpleResult(text != null ? text : "Failed to parse response");
        }
    }

    private static void sleep(Duration delay) {
        try {
            Thread.sleep(delay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
