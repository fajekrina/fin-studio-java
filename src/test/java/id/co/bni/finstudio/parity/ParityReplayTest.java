package id.co.bni.finstudio.parity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.JsonNodeFactory;

/**
 * Replay parity: request di parity-fixtures/*.json (direkam dari Python oleh tools/parity/record.py)
 * dikirim ke service Java yang berjalan di DB snapshot yang sama, lalu respons dibandingkan dengan aturan:
 * nilai ULID dan created_at/updated_at cukup sama bentuknya; processing_time dan "type" error SSE diabaikan;
 * HTML hanya dibandingkan bila compare_html=true (setelah normalisasi whitespace).
 *
 * <pre>./gradlew parityTest -Dparity.baseUrl=https://fin-studio-java.staging.internal</pre>
 */
@Tag("parity")
@TestMethodOrder(MethodOrderer.MethodName.class)
class ParityReplayTest {

    private static final Pattern ULID = Pattern.compile("[0-9A-HJKMNP-TV-Z]{26}");
    private static final Set<String> TIMESTAMP_KEYS = Set.of("created_at", "updated_at", "as_of_date");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Map<String, String> VARIABLES = new HashMap<>(Map.of("run_id",
            String.valueOf(System.currentTimeMillis() / 1000)));
    private static final HttpClient HTTP = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    static Stream<Path> fixtures() throws IOException {
        Path dir = Path.of(System.getProperty("parity.fixtures", "parity-fixtures"));
        if (!Files.isDirectory(dir)) {
            return Stream.empty();
        }
        return Files.list(dir).filter(p -> p.toString().endsWith(".json")).sorted();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("fixtures")
    void replay(Path fixturePath) throws Exception {
        String baseUrl = System.getProperty("parity.baseUrl");
        assumeTrue(baseUrl != null && !baseUrl.isBlank(), "parity.baseUrl tidak di-set");

        JsonNode fixture = JSON.readTree(Files.readString(fixturePath));
        JsonNode req = fixture.get("request");
        JsonNode expected = fixture.get("response");

        StringBuilder url = new StringBuilder(baseUrl.replaceAll("/$", "")).append(fill(req.get("path").asString()));
        JsonNode query = req.get("query");
        if (query != null && query.isObject()) {
            List<String> parts = new ArrayList<>();
            for (Map.Entry<String, JsonNode> e : query.properties()) {
                parts.add(enc(e.getKey()) + "=" + enc(fill(e.getValue().asString())));
            }
            url.append('?').append(String.join("&", parts));
        }
        JsonNode body = req.get("body");
        HttpRequest.BodyPublisher publisher = body == null || body.isNull() ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(fill(JSON.writeValueAsString(body)));
        HttpResponse<String> response = HTTP.send(HttpRequest.newBuilder(URI.create(url.toString()))
                .timeout(Duration.ofMinutes(16))
                .header("Content-Type", "application/json")
                .method(req.get("method").asString(), publisher).build(), HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).as("status").isEqualTo(expected.get("status").asInt());

        JsonNode expectedBody = expected.get("body");
        if (fixture.path("sse").asBoolean()) {
            compareSse(expectedBody, response.body());
        } else if (expectedBody.isString()) {
            if (fixture.path("compare_html").asBoolean()) {
                assertThat(normalize(response.body())).isEqualTo(normalize(expectedBody.asString()));
            }
        } else if (!response.body().isEmpty()) {
            JsonNode actual = JSON.readTree(response.body());
            capture(fixture.get("capture"), actual);
            compare("$", expectedBody, actual);
        }
    }

    private static void compareSse(JsonNode expectedEvents, String stream) {
        List<JsonNode> actual = new ArrayList<>();
        for (String frame : stream.split("\n\n")) {
            if (frame.isBlank()) {
                continue;
            }
            String data = frame.startsWith("data: ") ? frame.substring(6) : frame;
            actual.add(data.equals("[DONE]") ? JsonNodeFactory.instance.stringNode(data) : JSON.readTree(data));
        }
        assertThat(actual).as("jumlah event SSE").hasSize(expectedEvents.size());
        for (int i = 0; i < actual.size(); i++) {
            compare("$event[" + i + "]", expectedEvents.get(i), actual.get(i));
        }
    }

    /** Perbandingan struktural dengan aturan abaikan. */
    static void compare(String path, JsonNode expected, JsonNode actual) {
        if (expected.isObject()) {
            assertThat(actual.isObject()).as(path + " object").isTrue();
            assertThat(names(actual)).as(path + " keys").isEqualTo(names(expected));
            for (Map.Entry<String, JsonNode> e : expected.properties()) {
                String key = e.getKey();
                JsonNode a = actual.get(key);
                if (TIMESTAMP_KEYS.contains(key) || key.equals("processing_time")
                        || (key.equals("type") && expected.has("error"))) {
                    assertThat(a.isNull()).as(path + "." + key + " null").isEqualTo(e.getValue().isNull());
                    continue;
                }
                compare(path + "." + key, e.getValue(), a);
            }
        } else if (expected.isArray()) {
            assertThat(actual.isArray()).as(path + " array").isTrue();
            assertThat(actual.size()).as(path + " size").isEqualTo(expected.size());
            for (int i = 0; i < expected.size(); i++) {
                compare(path + "[" + i + "]", expected.get(i), actual.get(i));
            }
        } else if (expected.isString() && ULID.matcher(expected.asString()).matches()) {
            assertThat(actual.isString() && ULID.matcher(actual.asString()).matches()).as(path + " ULID").isTrue();
        } else if (expected.isNumber()) {
            assertThat(actual.isNumber()).as(path + " number").isTrue();
            assertThat(actual.asDouble()).as(path).isEqualTo(expected.asDouble());
        } else {
            assertThat(actual).as(path).isEqualTo(expected);
        }
    }

    private static List<String> names(JsonNode node) {
        List<String> names = new ArrayList<>();
        for (Iterator<String> it = node.propertyNames().iterator(); it.hasNext(); ) {
            names.add(it.next());
        }
        names.sort(String::compareTo);
        return names;
    }

    private static void capture(JsonNode capture, JsonNode actual) {
        if (capture == null || !capture.isObject() || !actual.isObject()) {
            return;
        }
        for (Map.Entry<String, JsonNode> e : capture.properties()) {
            JsonNode value = actual.get(e.getValue().asString());
            if (value != null && !value.isNull()) {
                VARIABLES.put(e.getKey(), value.asString());
            }
        }
    }

    private static String fill(String template) {
        String result = template;
        for (Map.Entry<String, String> e : VARIABLES.entrySet()) {
            result = result.replace("{" + e.getKey() + "}", e.getValue());
        }
        return result;
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String normalize(String html) {
        return html.replaceAll("\\s+", " ").strip();
    }
}
