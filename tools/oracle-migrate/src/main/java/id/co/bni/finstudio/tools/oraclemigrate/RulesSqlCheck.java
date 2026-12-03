package id.co.bni.finstudio.tools.oraclemigrate;

import java.io.PrintStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Mode {@code rules-sql}: menjalankan {@code rules_sql} setiap kartu aktif di Oracle (read-only, 1 baris, timeout)
 * dan mengelompokkannya: OK, BISA_DIKONVERSI (versi hasil {@link RulesSqlLint} berhasil), atau MANUAL.
 * Tidak mengubah data apa pun.
 */
final class RulesSqlCheck {

    enum Status { OK, BISA_DIKONVERSI, MANUAL }

    record Entry(String cardingId, String widgetId, Status status, String detail, String converted) {}

    private static final int QUERY_TIMEOUT_SECONDS = 5;

    private final Connection rulesSource;
    private final Connection oracle;
    private final PrintStream out;

    /**
     * @param rulesSource database tempat {@code rules_sql} dibaca (sumber PostgreSQL atau Oracle)
     * @param oracle      koneksi Oracle untuk menjalankan query (sebaiknya user read-only)
     */
    RulesSqlCheck(Connection rulesSource, Connection oracle, PrintStream out) {
        this.rulesSource = rulesSource;
        this.oracle = oracle;
        this.out = out;
    }

    List<Entry> run() throws SQLException {
        List<Entry> entries = new ArrayList<>();
        try (PreparedStatement ps = rulesSource.prepareStatement(
                "SELECT carding_id, widget_id, rules_sql FROM carding_version WHERE is_active = ?")) {
            ps.setBoolean(1, true);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String sql = rs.getString(3);
                    if (sql == null || sql.isBlank()) {
                        continue;
                    }
                    entries.add(check(rs.getString(1), rs.getString(2), sql));
                }
            }
        }
        print(entries);
        return entries;
    }

    Entry check(String cardingId, String widgetId, String sql) {
        RulesSqlLint.Result lint = RulesSqlLint.analyze(sql);
        if (!RulesSqlLint.isSelect(sql)) {
            return new Entry(cardingId, widgetId, Status.MANUAL, "bukan SELECT", null);
        }
        String originalError = tryRun(stripSemicolon(sql));
        if (originalError == null) {
            return new Entry(cardingId, widgetId, Status.OK, String.join("; ", lint.findings()), null);
        }
        if (lint.changed(stripSemicolon(sql))) {
            String convertedError = tryRun(lint.converted());
            if (convertedError == null) {
                return new Entry(cardingId, widgetId, Status.BISA_DIKONVERSI, String.join("; ", lint.findings()),
                        lint.converted());
            }
            return new Entry(cardingId, widgetId, Status.MANUAL,
                    convertedError + (lint.findings().isEmpty() ? "" : " | " + String.join("; ", lint.findings())),
                    lint.converted());
        }
        return new Entry(cardingId, widgetId, Status.MANUAL,
                originalError + (lint.findings().isEmpty() ? "" : " | " + String.join("; ", lint.findings())), null);
    }

    private static String stripSemicolon(String sql) {
        return sql.strip().replaceAll("[;\\s]+$", "");
    }

    /** @return null bila berhasil, selain itu pesan error */
    private String tryRun(String sql) {
        try {
            boolean autoCommit = oracle.getAutoCommit();
            oracle.setAutoCommit(false);
            try (Statement st = oracle.createStatement()) {
                st.execute("SET TRANSACTION READ ONLY");
                st.setMaxRows(1);
                st.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
                try (ResultSet rs = st.executeQuery(sql)) {
                    rs.next(); // ambil satu baris: sebagian error (konversi tipe) baru muncul saat fetch
                    return null;
                }
            } finally {
                oracle.rollback();
                oracle.setAutoCommit(autoCommit);
            }
        } catch (SQLException e) {
            String message = e.getMessage() == null ? e.toString() : e.getMessage();
            return message.lines().findFirst().orElse(message);
        }
    }

    private void print(List<Entry> entries) {
        long ok = entries.stream().filter(e -> e.status() == Status.OK).count();
        long convertible = entries.stream().filter(e -> e.status() == Status.BISA_DIKONVERSI).count();
        long manual = entries.stream().filter(e -> e.status() == Status.MANUAL).count();
        out.printf("rules_sql kartu aktif: %d (OK %d, bisa dikonversi %d, manual %d)%n%n",
                entries.size(), ok, convertible, manual);
        out.println("| carding_id | widget_id | Status | Catatan |");
        out.println("|---|---|---|---|");
        for (Entry e : entries) {
            out.printf("| %s | %s | %s | %s |%n", e.cardingId(), e.widgetId(), e.status(),
                    e.detail().replace("|", "\\|"));
        }
        for (Entry e : entries) {
            if (e.converted() != null) {
                out.printf("%n-- %s (%s), usulan Oracle:%n%s%n", e.cardingId(), e.status(), e.converted());
            }
        }
    }
}
