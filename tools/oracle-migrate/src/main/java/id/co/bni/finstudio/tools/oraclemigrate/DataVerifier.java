package id.co.bni.finstudio.tools.oraclemigrate;

import id.co.bni.finstudio.tools.oraclemigrate.ColumnValues.Column;
import id.co.bni.finstudio.tools.oraclemigrate.ColumnValues.Kind;
import id.co.bni.finstudio.tools.oraclemigrate.Tables.Table;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Mode {@code verify}: membandingkan setiap baris sumber dan target lewat hash SHA-256 dari nilai kanonik.
 * Urutan baris diambil dari primary key yang diurutkan di Java (bukan ORDER BY), supaya perbedaan collation
 * PostgreSQL dan Oracle tidak berpengaruh.
 */
final class DataVerifier {

    private static final int MAX_LISTED = 10;

    private final Connection source;
    private final Connection target;
    private final PrintStream out;

    DataVerifier(Connection source, Connection target, PrintStream out) {
        this.source = source;
        this.target = target;
        this.out = out;
    }

    record TableResult(String table, int sourceRows, int targetRows, List<String> missing, List<String> extra,
            List<String> different) {
        boolean ok() {
            return sourceRows == targetRows && missing.isEmpty() && extra.isEmpty() && different.isEmpty();
        }
    }

    /** @return true bila semua tabel identik */
    boolean verify() throws SQLException {
        out.println("| Tabel | Sumber | Target | Hilang | Lebih | Berbeda | Hasil |");
        out.println("|---|---|---|---|---|---|---|");
        List<TableResult> results = new ArrayList<>();
        for (Table table : Tables.IN_FK_ORDER) {
            TableResult r = verifyTable(table);
            results.add(r);
            out.printf("| %s | %d | %d | %d | %d | %d | %s |%n", r.table(), r.sourceRows(), r.targetRows(),
                    r.missing().size(), r.extra().size(), r.different().size(), r.ok() ? "OK" : "**BEDA**");
        }
        boolean allOk = true;
        for (TableResult r : results) {
            if (!r.ok()) {
                allOk = false;
                printKeys(r.table(), "hilang di target", r.missing());
                printKeys(r.table(), "hanya ada di target", r.extra());
                printKeys(r.table(), "isi berbeda", r.different());
            }
        }
        return allOk;
    }

    private void printKeys(String table, String label, List<String> keys) {
        if (keys.isEmpty()) {
            return;
        }
        out.printf("%n%s, %s (%d): %s%s%n", table, label, keys.size(),
                String.join(", ", keys.subList(0, Math.min(MAX_LISTED, keys.size()))),
                keys.size() > MAX_LISTED ? ", ..." : "");
    }

    TableResult verifyTable(Table table) throws SQLException {
        Map<String, Column> sourceColumns = DataTransfer.describe(source, table.name());
        Map<String, Column> targetColumns = DataTransfer.describe(target, table.name());
        List<String> columns = ColumnValues.commonColumns(sourceColumns, targetColumns);

        TreeMap<String, String> sourceRows = rowHashes(source, table, columns, sourceColumns, targetColumns);
        TreeMap<String, String> targetRows = rowHashes(target, table, columns, targetColumns, sourceColumns);

        List<String> missing = new ArrayList<>();
        List<String> different = new ArrayList<>();
        for (Map.Entry<String, String> e : sourceRows.entrySet()) {
            String other = targetRows.get(e.getKey());
            if (other == null) {
                missing.add(e.getKey());
            } else if (!other.equals(e.getValue())) {
                different.add(e.getKey());
            }
        }
        TreeSet<String> extra = new TreeSet<>(targetRows.keySet());
        extra.removeAll(sourceRows.keySet());
        return new TableResult(table.name(), sourceRows.size(), targetRows.size(), missing, List.copyOf(extra),
                different);
    }

    /** PK kanonik → hash baris. {@code other} dipakai agar boolean/JSON diperlakukan sama di kedua sisi. */
    private static TreeMap<String, String> rowHashes(Connection connection, Table table, List<String> columns,
            Map<String, Column> own, Map<String, Column> other) throws SQLException {
        TreeMap<String, String> hashes = new TreeMap<>();
        MessageDigest sha = sha256();
        try (Statement st = connection.createStatement()) {
            st.setFetchSize(500);
            try (ResultSet rs = st.executeQuery("SELECT " + String.join(", ", columns) + " FROM " + table.name())) {
                while (rs.next()) {
                    StringBuilder row = new StringBuilder();
                    StringBuilder key = new StringBuilder();
                    for (int i = 0; i < columns.size(); i++) {
                        String name = columns.get(i);
                        Kind kind = own.get(name).kind();
                        Kind otherKind = other.get(name).kind();
                        boolean asBoolean = kind == Kind.BOOLEAN || otherKind == Kind.BOOLEAN;
                        boolean asJson = kind == Kind.JSON || otherKind == Kind.JSON;
                        String value = ColumnValues.canonical(ColumnValues.read(rs, i + 1, kind), asBoolean, asJson);
                        row.append(value).append('\u001F');
                        if (table.primaryKey().contains(name)) {
                            key.append(key.isEmpty() ? "" : "|").append(value);
                        }
                    }
                    sha.reset();
                    hashes.put(key.toString(),
                            HexFormat.of().formatHex(sha.digest(row.toString().getBytes(StandardCharsets.UTF_8))));
                }
            }
        }
        return hashes;
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
