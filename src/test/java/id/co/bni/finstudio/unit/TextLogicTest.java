package id.co.bni.finstudio.unit;

import static org.assertj.core.api.Assertions.assertThat;

import id.co.bni.finstudio.common.mention.MentionParser;
import id.co.bni.finstudio.llm.application.GenerateResponse;
import id.co.bni.finstudio.llm.application.LlmResponseParser;
import id.co.bni.finstudio.preview.DummyCustomerDataGenerator;
import id.co.bni.finstudio.preview.QueryParamCoercion;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

/** Logika teks yang wajib identik dengan Python. */
class TextLogicTest {

    // ------------------------------------------------------------ MentionParser

    @Test
    void mentionsAreUniqueInOrderAndLowercased() {
        assertThat(MentionParser.extractMentions("Show @User_Name and @user_email and @user_name"))
                .containsExactly("user_name", "user_email");
        assertThat(MentionParser.extractMentions("@transaction_amount > 10K")).containsExactly("transaction_amount");
    }

    @Test
    void hasMentionsAndHighlightAreCaseSensitive() {
        assertThat(MentionParser.hasMentions("hello @User")).isFalse();
        assertThat(MentionParser.hasMentions("hello @user")).isTrue();
        assertThat(MentionParser.highlightMentions("a @x_1 b @Y")).isEqualTo("a **@x_1** b @Y");
    }

    // -------------------------------------------------------- LlmResponseParser

    @Test
    void htmlKeywordsAreSubstringMatches() {
        assertThat(LlmResponseParser.isHtmlRequest("Tolong BUILD widget")).isTrue();
        // "ui" ada di dalam "quiz", "js" di dalam "adjsut": substring match seperti Python
        assertThat(LlmResponseParser.isHtmlRequest("quiz")).isTrue();
        assertThat(LlmResponseParser.isHtmlRequest("halo apa kabar")).isFalse();
    }

    @Test
    void parsesFencedJson() {
        GenerateResponse r = LlmResponseParser.parse(
                "```json\n{\"content\": \"ok\", \"html\": \"```html\\n<div/>\\n```\", \"query\": \"q\"}\n```",
                "Widget generated");
        assertThat(r.content()).isEqualTo("ok");
        assertThat(r.html()).isEqualTo("<div/>");
        assertThat(r.query()).isEqualTo("q");
        assertThat(r.card()).isNull();
    }

    @Test
    void invalidJsonFallsBackToRawContent() {
        GenerateResponse r = LlmResponseParser.parse("  just text  ", "Widget generated");
        assertThat(r.content()).isEqualTo("just text");
        assertThat(r.html()).isNull();
    }

    @Test
    void missingContentUsesDefault() {
        assertThat(LlmResponseParser.parse("{\"html\": null}", "Conversation response").content())
                .isEqualTo("Conversation response");
    }

    @Test
    void cardStringIsParsedAndNonObjectBecomesNull() {
        assertThat(LlmResponseParser.parse("{\"card\": \"{\\\"a\\\": 1}\"}", "x").card()).containsEntry("a", 1);
        assertThat(LlmResponseParser.parse("{\"card\": \"not json\"}", "x").card()).isNull();
        assertThat(LlmResponseParser.parse("{\"card\": [1, 2]}", "x").card()).isNull();
        assertThat(LlmResponseParser.parse("{\"card\": {\"b\": true}}", "x").card()).containsEntry("b", true);
    }

    @Test
    void jsonThatIsNotAnObjectIsTreatedAsText() {
        assertThat(LlmResponseParser.parse("[1, 2]", "x").content()).isEqualTo("[1, 2]");
    }

    @Test
    void stripMarkdownCodeBlocks() {
        assertThat(LlmResponseParser.stripMarkdownCodeBlocks("```html\n<p>a</p>\n```")).isEqualTo("<p>a</p>");
        assertThat(LlmResponseParser.stripMarkdownCodeBlocks("```\n<p>b</p>```")).isEqualTo("<p>b</p>");
        assertThat(LlmResponseParser.stripMarkdownCodeBlocks("  <p>c</p>  ")).isEqualTo("<p>c</p>");
    }

    /** System prompt disalin byte-per-byte dari Python (checksum dihitung dari domains/llm/_service.py). */
    @Test
    void systemPromptsAreByteIdenticalToPython() throws Exception {
        assertThat(sha256("prompts/widget-system.txt"))
                .isEqualTo("072791a153507c8281267f6113a041852e6a444e96ccc169f97f6882dfb34065");
        assertThat(sha256("prompts/conversation-system.txt"))
                .isEqualTo("411068a89184654711abf8736b1a64198d70e33c156bbf8eded267d2b070fce2");
    }

    // ------------------------------------------------------- Preview helpers

    @Test
    void queryParamCoercionFollowsPython() {
        assertThat(QueryParamCoercion.coerce("TRUE")).isEqualTo(true);
        assertThat(QueryParamCoercion.coerce("false")).isEqualTo(false);
        assertThat(QueryParamCoercion.coerce("30")).isEqualTo(30L);
        assertThat(QueryParamCoercion.coerce("99999999999999999999")).isEqualTo(new BigInteger("99999999999999999999"));
        assertThat(QueryParamCoercion.coerce("-5")).isEqualTo(-5.0);
        assertThat(QueryParamCoercion.coerce("1.5")).isEqualTo(1.5);
        assertThat(QueryParamCoercion.coerce("1e3")).isEqualTo(1000.0);
        assertThat(QueryParamCoercion.coerce("1_000")).isEqualTo(1000.0);
        assertThat(QueryParamCoercion.coerce("inf")).isEqualTo(Double.POSITIVE_INFINITY);
        assertThat(QueryParamCoercion.coerce("HNI")).isEqualTo("HNI");
        assertThat(QueryParamCoercion.coerce("1_")).isEqualTo("1_");
    }

    @Test
    void dummyDataHasExactlyThePythonKeysInOrder() throws IOException {
        List<String> pythonKeys;
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("parity/python-dummy-keys.txt")) {
            pythonKeys = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
        Map<String, Object> data = new DummyCustomerDataGenerator().generate(RandomGenerator.of("L64X128MixRandom"));
        assertThat(data.keySet()).containsExactlyElementsOf(pythonKeys);
    }

    @Test
    void dummyDataRangesAreInclusive() {
        DummyCustomerDataGenerator generator = new DummyCustomerDataGenerator();
        for (int i = 0; i < 500; i++) {
            Map<String, Object> d = generator.generate();
            assertThat((Long) d.get("age")).isBetween(25L, 75L);
            assertThat((Long) d.get("portfolio_rd_pasar_uang_active")).isBetween(0L, 3L);
            assertThat((String) d.get("cif")).startsWith("CIF").hasSize(10);
        }
    }

    private String sha256(String resource) throws Exception {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(resource)) {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(in.readAllBytes()));
        }
    }
}
