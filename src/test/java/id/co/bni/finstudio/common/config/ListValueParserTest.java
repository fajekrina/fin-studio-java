package id.co.bni.finstudio.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ListValueParserTest {

    @Test
    void parsesJsonArrayLikePydanticSettings() {
        assertThat(ListValueParser.parse("[\"https://a.example\", \"https://b.example\"]"))
                .containsExactly("https://a.example", "https://b.example");
    }

    @Test
    void parsesWildcardJsonArray() {
        assertThat(ListValueParser.parse("[\"*\"]")).containsExactly("*");
    }

    @Test
    void parsesCommaSeparated() {
        assertThat(ListValueParser.parse(" https://a.example , https://b.example "))
                .containsExactly("https://a.example", "https://b.example");
    }

    @Test
    void emptyValuesGiveEmptyList() {
        assertThat(ListValueParser.parse(null)).isEmpty();
        assertThat(ListValueParser.parse("")).isEmpty();
        assertThat(ListValueParser.parse("[]")).isEmpty();
        assertThat(ListValueParser.parse("  ")).isEmpty();
    }
}
