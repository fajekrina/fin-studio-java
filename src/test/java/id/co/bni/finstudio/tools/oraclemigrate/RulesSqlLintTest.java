package id.co.bni.finstudio.tools.oraclemigrate;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RulesSqlLintTest {

    @Test
    void limitAndTrailingSemicolon() {
        RulesSqlLint.Result r = RulesSqlLint.analyze("SELECT a FROM t LIMIT 10;");
        assertThat(r.converted()).isEqualTo("SELECT a FROM t FETCH FIRST 10 ROWS ONLY");
        assertThat(r.findings()).anyMatch(f -> f.startsWith("titik koma")).anyMatch(f -> f.startsWith("LIMIT"));
    }

    @Test
    void limitWithOffsetInBothOrders() {
        assertThat(RulesSqlLint.analyze("SELECT a FROM t LIMIT 5 OFFSET 10").converted())
                .isEqualTo("SELECT a FROM t OFFSET 10 ROWS FETCH NEXT 5 ROWS ONLY");
        assertThat(RulesSqlLint.analyze("SELECT a FROM t OFFSET 10 LIMIT 5").converted())
                .isEqualTo("SELECT a FROM t OFFSET 10 ROWS FETCH NEXT 5 ROWS ONLY");
    }

    @Test
    void ilikeBecomesUpperLike() {
        assertThat(RulesSqlLint.analyze("SELECT * FROM t WHERE c.name ILIKE '%budi%'").converted())
                .isEqualTo("SELECT * FROM t WHERE UPPER(c.name) LIKE UPPER('%budi%')");
        assertThat(RulesSqlLint.analyze("SELECT * FROM t WHERE name NOT ILIKE 'a''b'").converted())
                .isEqualTo("SELECT * FROM t WHERE UPPER(name) NOT LIKE UPPER('a''b')");
    }

    @Test
    void castsAndNow() {
        RulesSqlLint.Result r = RulesSqlLint.analyze("SELECT amount::numeric, '5'::int FROM t WHERE d < now()");
        assertThat(r.converted())
                .isEqualTo("SELECT CAST(amount AS NUMBER), CAST('5' AS NUMBER(10)) FROM t WHERE d < SYSTIMESTAMP");
        assertThat(RulesSqlLint.analyze("SELECT x::uuid FROM t").findings())
                .anyMatch(f -> f.contains("tidak dikenal"));
    }

    @Test
    void reportOnlyPatternsAreNotConverted() {
        String sql = "SELECT date_trunc('month', d), string_agg(n, ',') FROM t WHERE d > now() - INTERVAL '30 days'";
        RulesSqlLint.Result r = RulesSqlLint.analyze(sql);
        assertThat(r.findings()).anyMatch(f -> f.contains("date_trunc"))
                .anyMatch(f -> f.contains("string_agg"))
                .anyMatch(f -> f.contains("INTERVAL"));
        assertThat(r.converted()).contains("date_trunc(").contains("string_agg(");
    }

    @Test
    void oracleSqlIsUnchanged() {
        String sql = "SELECT 1 AS total FROM dual FETCH FIRST 1 ROWS ONLY";
        RulesSqlLint.Result r = RulesSqlLint.analyze(sql);
        assertThat(r.findings()).isEmpty();
        assertThat(r.changed(sql)).isFalse();
    }

    @Test
    void selectDetection() {
        assertThat(RulesSqlLint.isSelect("  with x as (select 1 from dual) select * from x")).isTrue();
        assertThat(RulesSqlLint.isSelect("SELECT 1")).isTrue();
        assertThat(RulesSqlLint.isSelect("DELETE FROM t")).isFalse();
    }
}
