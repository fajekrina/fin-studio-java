package id.co.bni.finstudio.common.config;

import java.util.Arrays;
import java.util.List;

/**
 * Membaca nilai list dari env var dalam dua format:
 * JSON array ala pydantic-settings ({@code ["https://a","https://b"]}) atau comma-separated ({@code https://a,https://b}).
 */
public final class ListValueParser {

    private ListValueParser() {}

    public static List<String> parse(String raw) {
        if (raw == null) {
            return List.of();
        }
        String value = raw.strip();
        if (value.startsWith("[") && value.endsWith("]")) {
            value = value.substring(1, value.length() - 1);
        }
        if (value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(","))
                .map(String::strip)
                .map(ListValueParser::unquote)
                .filter(item -> !item.isEmpty())
                .toList();
    }

    private static String unquote(String item) {
        if (item.length() >= 2) {
            char first = item.charAt(0);
            char last = item.charAt(item.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return item.substring(1, item.length() - 1).strip();
            }
        }
        return item;
    }
}
