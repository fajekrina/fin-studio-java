package id.co.bni.finstudio.tools.oraclemigrate;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mendeteksi sintaks khas PostgreSQL di {@code rules_sql} dan membuat usulan konversi sederhana ke Oracle.
 * Hanya pola yang aman diubah secara mekanis yang dikonversi; sisanya hanya dilaporkan.
 */
final class RulesSqlLint {

    record Result(List<String> findings, String converted) {
        boolean changed(String original) {
            return !converted.equals(original);
        }
    }

    private static final Pattern LIMIT_OFFSET = Pattern.compile(
            "\\s+LIMIT\\s+(\\d+)(?:\\s+OFFSET\\s+(\\d+))?\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern OFFSET_LIMIT = Pattern.compile(
            "\\s+OFFSET\\s+(\\d+)\\s+LIMIT\\s+(\\d+)\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ILIKE = Pattern.compile(
            "([A-Za-z_][\\w.]*)\\s+(NOT\\s+)?ILIKE\\s+('(?:[^']|'')*')", Pattern.CASE_INSENSITIVE);
    private static final Pattern CAST = Pattern.compile(
            "([A-Za-z_][\\w.]*|'(?:[^']|'')*'|\\d+(?:\\.\\d+)?)::([A-Za-z_][\\w ]*?)(?=[\\s,)]|$)");
    private static final Pattern NOW = Pattern.compile("\\bnow\\(\\)", Pattern.CASE_INSENSITIVE);
    private static final Pattern TRAILING_SEMICOLON = Pattern.compile("[;\\s]+$");

    /** Pola yang hanya dilaporkan (konversinya bergantung konteks). */
    private static final Map<Pattern, String> REPORT_ONLY = Map.of(
            Pattern.compile("\\bINTERVAL\\s+'[^']*\\b(day|days|month|months|hour|hours|minute|minutes)'",
                    Pattern.CASE_INSENSITIVE),
            "INTERVAL gaya PostgreSQL ('30 days'); Oracle: INTERVAL '30' DAY",
            Pattern.compile("\\bdate_trunc\\s*\\(", Pattern.CASE_INSENSITIVE),
            "date_trunc(); Oracle: TRUNC(tanggal, 'MM'/'DD'/...)",
            Pattern.compile("\\bstring_agg\\s*\\(", Pattern.CASE_INSENSITIVE),
            "string_agg(); Oracle: LISTAGG(... ) WITHIN GROUP (ORDER BY ...)",
            Pattern.compile("\\b(ARRAY\\[|ANY\\s*\\()", Pattern.CASE_INSENSITIVE),
            "array PostgreSQL; Oracle: IN (...) atau tabel",
            Pattern.compile("->>?|#>>?", Pattern.CASE_INSENSITIVE),
            "operator JSON PostgreSQL; Oracle: JSON_VALUE / JSON_QUERY",
            Pattern.compile("\\bgenerate_series\\s*\\(", Pattern.CASE_INSENSITIVE),
            "generate_series(); Oracle: CONNECT BY LEVEL atau recursive WITH");

    private static final Map<String, String> TYPE_MAP = Map.of(
            "text", "VARCHAR2(4000)",
            "varchar", "VARCHAR2(4000)",
            "int", "NUMBER(10)",
            "integer", "NUMBER(10)",
            "bigint", "NUMBER(19)",
            "numeric", "NUMBER",
            "date", "DATE",
            "timestamp", "TIMESTAMP");

    private RulesSqlLint() {}

    static Result analyze(String sql) {
        List<String> findings = new ArrayList<>();
        String s = sql.strip();

        if (TRAILING_SEMICOLON.matcher(s).find() && s.endsWith(";")) {
            findings.add("titik koma di akhir (dibuang)");
        }
        s = TRAILING_SEMICOLON.matcher(s).replaceAll("");

        Matcher offsetLimit = OFFSET_LIMIT.matcher(s);
        Matcher limit = LIMIT_OFFSET.matcher(s);
        if (offsetLimit.find()) {
            findings.add("OFFSET ... LIMIT -> OFFSET ... ROWS FETCH NEXT ... ROWS ONLY");
            s = s.substring(0, offsetLimit.start())
                    + " OFFSET " + offsetLimit.group(1) + " ROWS FETCH NEXT " + offsetLimit.group(2) + " ROWS ONLY";
        } else if (limit.find()) {
            findings.add("LIMIT -> FETCH FIRST ... ROWS ONLY");
            String offset = limit.group(2);
            s = s.substring(0, limit.start()) + (offset == null
                    ? " FETCH FIRST " + limit.group(1) + " ROWS ONLY"
                    : " OFFSET " + offset + " ROWS FETCH NEXT " + limit.group(1) + " ROWS ONLY");
        }

        Matcher ilike = ILIKE.matcher(s);
        if (ilike.find()) {
            findings.add("ILIKE -> UPPER(...) LIKE UPPER(...)");
            s = ilike.replaceAll(m -> Matcher.quoteReplacement("UPPER(" + m.group(1) + ") "
                    + (m.group(2) == null ? "" : "NOT ") + "LIKE UPPER(" + m.group(3) + ")"));
        }

        Matcher cast = CAST.matcher(s);
        StringBuilder castOut = new StringBuilder();
        boolean castFound = false;
        while (cast.find()) {
            String type = cast.group(2).strip().toLowerCase(Locale.ROOT);
            String oracleType = TYPE_MAP.get(type);
            if (oracleType == null) {
                findings.add("cast ::" + type + " (tipe tidak dikenal, perlu dicek manual)");
                cast.appendReplacement(castOut, Matcher.quoteReplacement(cast.group()));
            } else {
                castFound = true;
                cast.appendReplacement(castOut,
                        Matcher.quoteReplacement("CAST(" + cast.group(1) + " AS " + oracleType + ")"));
            }
        }
        cast.appendTail(castOut);
        if (castFound) {
            findings.add("x::tipe -> CAST(x AS tipe)");
        }
        s = castOut.toString();

        if (NOW.matcher(s).find()) {
            findings.add("now() -> SYSTIMESTAMP");
            s = NOW.matcher(s).replaceAll("SYSTIMESTAMP");
        }

        REPORT_ONLY.forEach((pattern, message) -> {
            if (pattern.matcher(sql).find()) {
                findings.add("perlu diubah manual: " + message);
            }
        });
        return new Result(List.copyOf(findings), s);
    }

    static boolean isSelect(String sql) {
        String s = sql.strip().toUpperCase(Locale.ROOT);
        return s.startsWith("SELECT") || s.startsWith("WITH");
    }
}
