package id.co.bni.finstudio.tools.oraclemigrate;

import static org.assertj.core.api.Assertions.assertThat;

import id.co.bni.finstudio.tools.oraclemigrate.ColumnValues.Kind;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Types;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ColumnValuesTest {

    @Test
    void kindFromPostgresAndOracleMetadata() {
        assertThat(ColumnValues.kindOf(Types.VARCHAR, "text")).isEqualTo(Kind.STRING);
        assertThat(ColumnValues.kindOf(Types.VARCHAR, "VARCHAR2")).isEqualTo(Kind.STRING);
        assertThat(ColumnValues.kindOf(Types.OTHER, "jsonb")).isEqualTo(Kind.JSON);
        assertThat(ColumnValues.kindOf(Types.OTHER, "json")).isEqualTo(Kind.JSON);
        assertThat(ColumnValues.kindOf(2016, "JSON")).isEqualTo(Kind.JSON);
        assertThat(ColumnValues.kindOf(Types.BIT, "bool")).isEqualTo(Kind.BOOLEAN);
        assertThat(ColumnValues.kindOf(Types.BOOLEAN, "BOOLEAN")).isEqualTo(Kind.BOOLEAN);
        assertThat(ColumnValues.kindOf(Types.TIMESTAMP, "timestamptz")).isEqualTo(Kind.TIMESTAMP_TZ);
        assertThat(ColumnValues.kindOf(-101, "TIMESTAMP WITH TIME ZONE")).isEqualTo(Kind.TIMESTAMP_TZ);
        assertThat(ColumnValues.kindOf(Types.TIMESTAMP, "timestamp")).isEqualTo(Kind.TIMESTAMP);
        assertThat(ColumnValues.kindOf(Types.CLOB, "CLOB")).isEqualTo(Kind.CLOB);
        assertThat(ColumnValues.kindOf(Types.NUMERIC, "NUMBER")).isEqualTo(Kind.NUMBER);
        assertThat(ColumnValues.kindOf(Types.INTEGER, "int4")).isEqualTo(Kind.NUMBER);
    }

    @Test
    void canonicalTreatsEmptyStringAsNull() {
        assertThat(ColumnValues.canonical(null, false, false)).isEqualTo(ColumnValues.NULL);
        assertThat(ColumnValues.canonical("", false, false)).isEqualTo(ColumnValues.NULL);
        assertThat(ColumnValues.canonical("x", false, false)).isEqualTo("x");
    }

    @Test
    void canonicalNumbersAndBooleans() {
        assertThat(ColumnValues.canonical(new BigDecimal("1.50"), false, false)).isEqualTo("1.5");
        assertThat(ColumnValues.canonical(new BigDecimal("100"), false, false)).isEqualTo("100");
        assertThat(ColumnValues.canonical(new BigDecimal("0.00"), false, false)).isEqualTo("0");
        assertThat(ColumnValues.canonical(7, false, false)).isEqualTo("7");
        assertThat(ColumnValues.canonical(BigDecimal.ONE, true, false)).isEqualTo("true");
        assertThat(ColumnValues.canonical(Boolean.FALSE, true, false)).isEqualTo("false");
    }

    @Test
    void canonicalTimestamps() {
        OffsetDateTime jakarta = OffsetDateTime.of(2026, 1, 1, 7, 0, 0, 0, ZoneOffset.ofHours(7));
        OffsetDateTime utc = OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
        assertThat(ColumnValues.canonical(jakarta, false, false))
                .isEqualTo(ColumnValues.canonical(utc, false, false))
                .isEqualTo("2026-01-01T00:00:00Z");
        assertThat(ColumnValues.canonical(LocalDateTime.of(2026, 1, 1, 10, 0, 0, 123_456_789), false, false))
                .isEqualTo("2026-01-01T10:00:00.123456");
    }

    @Test
    void canonicalJsonIgnoresKeyOrderAndWhitespace() {
        String a = ColumnValues.canonical("{\"b\": 1, \"a\": {\"d\": 2, \"c\": [3, null]}}", false, true);
        String b = ColumnValues.canonical("{\"a\":{\"c\":[3,null],\"d\":2},\"b\":1}", false, true);
        assertThat(a).isEqualTo(b).isEqualTo("{\"a\":{\"c\":[3,null],\"d\":2},\"b\":1}");
        assertThat(ColumnValues.canonicalJson("{bukan json")).startsWith("INVALID_JSON:");
    }

    @Test
    void toBooleanAcceptsCommonForms() {
        assertThat(ColumnValues.toBoolean(1)).isTrue();
        assertThat(ColumnValues.toBoolean(0)).isFalse();
        assertThat(ColumnValues.toBoolean("t")).isTrue();
        assertThat(ColumnValues.toBoolean("false")).isFalse();
    }

    @Test
    void envParsesDotEnvLines() {
        assertThat(Env.parseLine("# komentar")).isEmpty();
        assertThat(Env.parseLine("")).isEmpty();
        assertThat(Env.parseLine("TANPA_SAMA_DENGAN")).isEmpty();
        assertThat(Env.parseLine(" KEY = \"nilai dengan spasi\" ")).get()
                .satisfies(kv -> assertThat(kv).containsExactly("KEY", "nilai dengan spasi"));
        assertThat(Env.parseLine("URL=jdbc:oracle:thin:@//h:1521/s?a=b")).get()
                .satisfies(kv -> assertThat(kv).containsExactly("URL", "jdbc:oracle:thin:@//h:1521/s?a=b"));
    }

    @Test
    void cliRejectsMissingModeAndMissingConfiguration() {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8);
        Env empty = new Env(Path.of("tidak-ada.env"), Map.of());

        assertThat(OracleMigrate.run(new String[0], empty, out)).isEqualTo(2);
        assertThat(OracleMigrate.run(new String[] {"hapus-semua"}, empty, out)).isEqualTo(2);
        assertThat(OracleMigrate.run(new String[] {"audit"}, empty, out)).isEqualTo(2);
        assertThat(buffer.toString(StandardCharsets.UTF_8)).contains("SRC_DB_URL belum di-set");

        Env wrongDriver = new Env(Path.of("tidak-ada.env"),
                Map.of("SRC_DB_URL", "jdbc:oracle:thin:@//h:1521/s", "SRC_DB_USERNAME", "u"));
        assertThat(OracleMigrate.run(new String[] {"audit"}, wrongDriver, out)).isEqualTo(2);
        assertThat(buffer.toString(StandardCharsets.UTF_8)).contains("harus diawali jdbc:postgresql:");
    }
}
