package id.co.bni.finstudio.llm.infrastructure;

import id.co.bni.finstudio.common.error.TypedException;
import id.co.bni.finstudio.llm.port.LlmCallContext;
import id.co.bni.finstudio.llm.port.LlmClient;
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
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Client OpenAI-compatible {@code POST /chat/completions}: Groq dan OpenRouter.
 * Meniru perilaku SDK {@code groq}/{@code openai} Python: retry 2x untuk koneksi/timeout/408/409/429/5xx,
 * respons kosong = error {@code ValueError}, status error = exception bertipe nama class SDK.
 */
public class OpenAiCompatibleClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleClient.class);
    private static final int MAX_RETRIES = 2;

    private final String providerName;
    private final String displayName;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final Duration timeout;
    private final HttpClient http;
    private final JsonMapper json;
    private Duration retryBaseDelay = Duration.ofMillis(500);

    public OpenAiCompatibleClient(String providerName, String displayName, String baseUrl, String apiKey, String model,
            Duration timeout, HttpClient http, JsonMapper json) {
        this.providerName = providerName;
        this.displayName = displayName;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey == null ? "" : apiKey;
        this.model = model;
        this.timeout = timeout;
        this.http = http;
        this.json = json;
    }

    /** Untuk test: percepat backoff retry. */
    public void setRetryBaseDelay(Duration retryBaseDelay) {
        this.retryBaseDelay = retryBaseDelay;
    }

    @Override
    public String providerName() {
        return providerName;
    }

    @Override
    public String complete(List<LlmMessage> messages, int maxTokens, double temperature, LlmCallContext context) {
        ObjectNode body = json.createObjectNode();
        ArrayNode list = body.putArray("messages");
        for (LlmMessage message : messages) {
            list.addObject().put("role", message.role()).put("content", message.content());
        }
        body.put("model", model);
        body.put("temperature", temperature);
        body.put("max_tokens", maxTokens);

        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions"))
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build();

        for (int attempt = 0; ; attempt++) {
            try {
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();
                if (status >= 200 && status < 300) {
                    return extractContent(response.body());
                }
                if (attempt < MAX_RETRIES && isRetryable(status)) {
                    sleep(attempt);
                    continue;
                }
                log.error("{} API error: status={} body={}", displayName, status, response.body());
                throw new TypedException(errorTypeFor(status), "Error code: " + status + " - " + response.body());
            } catch (HttpTimeoutException e) {
                if (attempt < MAX_RETRIES) {
                    sleep(attempt);
                    continue;
                }
                log.error("{} API error: {}", displayName, e.toString());
                throw new TypedException("APITimeoutError", "Request timed out.", e);
            } catch (IOException e) {
                if (attempt < MAX_RETRIES) {
                    sleep(attempt);
                    continue;
                }
                log.error("{} API error: {}", displayName, e.toString());
                throw new TypedException("APIConnectionError", "Connection error.", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new TypedException("CancelledError", "Request interrupted", e);
            }
        }
    }

    private String extractContent(String responseBody) {
        JsonNode root = json.readTree(responseBody);
        JsonNode content = root.path("choices").path(0).path("message").path("content");
        if (content.isMissingNode() || content.isNull() || content.asString("").isEmpty()) {
            log.error("{} API error: Empty response from {} API", displayName, displayName);
            throw new TypedException("ValueError", "Empty response from " + displayName + " API");
        }
        return content.asString();
    }

    private void sleep(int attempt) {
        long millis = Math.min(retryBaseDelay.toMillis() * (1L << attempt), 8000);
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TypedException("CancelledError", "Retry interrupted", e);
        }
    }

    private static boolean isRetryable(int status) {
        return status == 408 || status == 409 || status == 429 || status >= 500;
    }

    /** Nama class exception SDK openai/groq untuk status tersebut. */
    static String errorTypeFor(int status) {
        return switch (status) {
            case 400 -> "BadRequestError";
            case 401 -> "AuthenticationError";
            case 403 -> "PermissionDeniedError";
            case 404 -> "NotFoundError";
            case 409 -> "ConflictError";
            case 422 -> "UnprocessableEntityError";
            case 429 -> "RateLimitError";
            default -> status >= 500 ? "InternalServerError" : "APIStatusError";
        };
    }
}
