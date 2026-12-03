package id.co.bni.finstudio.llm.application;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.core.json.JsonReadFeature;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Logika teks LlmService Python yang harus identik. Fungsi murni, mudah diuji. */
public final class LlmResponseParser {

    private static final Logger log = LoggerFactory.getLogger(LlmResponseParser.class);

    /** Disalin apa adanya dari HTML_KEYWORDS Python (substring match, sengaja tidak "diperbaiki"). */
    static final List<String> HTML_KEYWORDS = List.of(
            "create", "build", "make", "generate", "design", "develop",
            "html", "css", "javascript", "js", "webpage", "website", "page",
            "component", "button", "form", "card", "menu", "navbar", "header",
            "footer", "sidebar", "modal", "popup", "dashboard", "layout",
            "template", "theme", "ui", "interface", "responsive", "mobile",
            "landing", "portfolio", "blog", "gallery", "slider", "carousel",
            "calculator", "calendar", "todo", "list", "table", "chart",
            "animation", "transition", "effect", "interactive", "dynamic");

    /** json.loads Python: menolak data sisa, menerima NaN/Infinity. */
    private static final JsonMapper PY_JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(JsonReadFeature.ALLOW_NON_NUMERIC_NUMBERS)
            .build();

    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

    private static final Pattern JSON_FENCE = Pattern.compile("```json\\n?");
    // UNIX_LINES: '$' hanya cocok sebelum '\n' di akhir teks, sama seperti Python.
    private static final Pattern TRAILING_FENCE = Pattern.compile("```\\n?$", Pattern.UNIX_LINES);
    private static final Pattern LEADING_FENCE = Pattern.compile("^```\\n?");
    private static final Pattern HTML_OPEN = Pattern.compile("^```html\\n?");
    private static final Pattern FENCE_CLOSE = Pattern.compile("\\n?```$", Pattern.UNIX_LINES);

    private LlmResponseParser() {}

    public static boolean isHtmlRequest(String prompt) {
        String lower = prompt.toLowerCase(Locale.ROOT);
        return HTML_KEYWORDS.stream().anyMatch(lower::contains);
    }

    /** {@code _strip_markdown_code_blocks}. */
    public static String stripMarkdownCodeBlocks(String html) {
        if (html == null || html.isEmpty()) {
            return html;
        }
        String result = HTML_OPEN.matcher(html).replaceFirst("");
        result = FENCE_CLOSE.matcher(result).replaceAll("");
        result = LEADING_FENCE.matcher(result).replaceFirst("");
        result = FENCE_CLOSE.matcher(result).replaceAll("");
        return result.strip();
    }

    /**
     * {@code _generate_widget} / {@code _handle_conversation} setelah panggilan LLM.
     * Perbedaan dari Python yang diterima: JSON valid tetapi bukan object diperlakukan seperti
     * gagal parse (Python crash 500); {@code content} null/bukan string memakai default/teks (Python 500).
     */
    public static GenerateResponse parse(String rawResponse, String defaultContent) {
        String response = JSON_FENCE.matcher(rawResponse).replaceAll("");
        response = TRAILING_FENCE.matcher(response).replaceAll("");
        response = LEADING_FENCE.matcher(response).replaceAll("");
        response = response.strip();

        JsonNode parsed;
        try {
            parsed = PY_JSON.readTree(response);
        } catch (JacksonException e) {
            return new GenerateResponse(response, null, null, null);
        }
        if (parsed == null || !parsed.isObject()) {
            return new GenerateResponse(response, null, null, null);
        }

        JsonNode contentNode = parsed.get("content");
        String content = contentNode == null || contentNode.isNull() ? defaultContent
                : contentNode.isString() ? contentNode.asString() : contentNode.toString();

        String html = stringOrNull(parsed.get("html"));
        if (html != null) {
            html = stripMarkdownCodeBlocks(html);
        }
        return new GenerateResponse(content, html, card(parsed.get("card")), stringOrNull(parsed.get("query")));
    }

    /** card harus object; string dicoba di-parse sebagai JSON object; selain itu null. */
    static Map<String, Object> card(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isObject()) {
            return PY_JSON.convertValue(node, MAP);
        }
        if (node.isString()) {
            try {
                JsonNode inner = PY_JSON.readTree(node.asString());
                if (inner != null && inner.isObject()) {
                    log.info("Parsed card field from JSON string");
                    return PY_JSON.convertValue(inner, MAP);
                }
            } catch (JacksonException e) {
                log.warn("Card field is a string but not valid JSON. Setting to None.");
                return null;
            }
            log.warn("Card field JSON string is not an object. Setting to None.");
            return null;
        }
        log.warn("Card field is not a dict, got type: {}. Setting to None.", node.getNodeType());
        return null;
    }

    private static String stringOrNull(JsonNode node) {
        return node != null && node.isString() ? node.asString() : null;
    }
}
