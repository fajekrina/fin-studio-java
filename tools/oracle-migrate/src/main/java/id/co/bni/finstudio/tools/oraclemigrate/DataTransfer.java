package id.co.bni.finstudio.tools.oraclemigrate;

import id.co.bni.finstudio.tools.oraclemigrate.ColumnValues.Column;
import id.co.bni.finstudio.tools.oraclemigrate.ColumnValues.Kind;
import id.co.bni.finstudio.tools.oraclemigrate.Tables.Table;
import java.io.PrintStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Mode {@code audit} (string kosong di sumber) dan {@code copy} (salin PostgreSQL → Oracle). */
final class DataTransfer {

    private final Connection source;
    private final Connection target;
    private final PrintStream out;
    private final int batchSize;

    DataTransfer(Connection source, Connection target, PrintStream out, int batchSize) {
        this.source = source;
        this.target = target;
        this.out = out;
        this.batchSize = batchSize;
    }

    record EmptyStringCount(String table, String column, long count, boolean notNull) {}

    /**
     * Menghitung string kosong per kolom teks di sumber. Oracle menyimpan '' sebagai NULL, jadi kolom NOT NULL
     * yang berisi '' akan gagal disalin (BLOCKER), dan kolom nullable akan terbaca null.
     */
    static List<EmptyStringCount> auditEmptyStrings(Connection source, PrintStream out) throws SQLException {
        List<EmptyStringCount> result = new ArrayList<>();
        out.println("| Tabel | Baris | Kolom | String kosong | Status |");
        out.println("|---|---|---|---|---|");
        for (Table table : Tables.IN_FK_ORDER) {
            long rows = count(source, "SELECT COUNT(*) FROM " + table.name());
            Map<String, Column> columns = describe(source, table.name());
            boolean any = false;
            for (Column column : columns.values()) {
                if (column.kind() != Kind.STRING && column.kind() != Kind.CLOB) {
                    continue;
                }
                long empty = count(source,
                        "SELECT COUNT(*) FROM " + table.name() + " WHERE " + column.name() + " = ''");
                if (empty > 0) {
                    any = true;
                    boolean notNull = !column.nullable();
                    result.add(new EmptyStringCount(table.name(), column.name(), empty, notNull));
                    out.printf("| %s | %d | %s | %d | %s |%n", table.name(), rows, column.name(), empty,
                            notNull ? "**BLOCKER** (NOT NULL)" : "menjadi NULL");
                }
            }
            if (!any) {
                out.printf("| %s | %d | - | 0 | OK |%n", table.name(), rows);
            }
        }
        return result;
    }

    /** Menyalin semua tabel. Target harus kosong, kecuali {@code truncate}. Mengembalikan jumlah baris per tabel. */
    List<String> copy(boolean truncate) throws SQLException {
        List<EmptyStringCount> blockers = auditEmptyStrings(source, out).stream()
                .filter(EmptyStringCount::notNull).toList();
        if (!blockers.isEmpty()) {
            throw new IllegalStateException("Ada string kosong di kolom NOT NULL (lihat BLOCKER di atas). "
                    + "Putuskan penanganannya dulu (ubah data sumber atau skema), lalu ulangi.");
        }

        target.setAutoCommit(false);
        source.setAutoCommit(false); // PostgreSQL hanya streaming (fetchSize) bila autocommit mati
        source.setReadOnly(true);

        ensureTargetEmpty(truncate);

        List<String> summary = new ArrayList<>();
        for (Table table : Tables.IN_FK_ORDER) {
            long copied = copyTable(table);
            summary.add(table.name() + ": " + copied);
            out.printf("Disalin %-22s %8d baris%n", table.name(), copied);
        }
        source.rollback();
        return summary;
    }

    private void ensureTargetEmpty(boolean truncate) throws SQLException {
        List<String> notEmpty = new ArrayList<>();
        for (Table table : Tables.IN_FK_ORDER) {
            if (count(target, "SELECT COUNT(*) FROM " + table.name()) > 0) {
                notEmpty.add(table.name());
            }
        }
        if (notEmpty.isEmpty()) {
            return;
        }
        if (!truncate) {
            throw new IllegalStateException("Tabel target tidak kosong: " + notEmpty
                    + ". Jalankan dengan --truncate untuk menghapus isinya lebih dulu.");
        }
        try (Statement st = target.createStatement()) {
            for (Table table : Tables.inReverseOrder()) {
                int deleted = st.executeUpdate("DELETE FROM " + table.name());
                out.printf("Dihapus  %-22s %8d baris%n", table.name(), deleted);
            }
        }
        target.commit();
    }

    private long copyTable(Table table) throws SQLException {
        Map<String, Column> sourceColumns = describe(source, table.name());
        Map<String, Column> targetColumns = describe(target, table.name());
        List<String> missing = new ArrayList<>(targetColumns.keySet());
        missing.removeAll(sourceColumns.keySet());
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Kolom target tidak ada di sumber (" + table.name() + "): " + missing);
        }
        List<String> columns = ColumnValues.commonColumns(sourceColumns, targetColumns);
        String columnList = String.join(", ", columns);
        String placeholders = String.join(", ", Collections.nCopies(columns.size(), "?"));

        long copied = 0;
        try (Statement select = source.createStatement();
                PreparedStatement insert = target.prepareStatement(
                        "INSERT INTO " + table.name() + " (" + columnList + ") VALUES (" + placeholders + ")")) {
            select.setFetchSize(batchSize);
            try (ResultSet rs = select.executeQuery("SELECT " + columnList + " FROM " + table.name())) {
                int pending = 0;
                while (rs.next()) {
                    for (int i = 0; i < columns.size(); i++) {
                        String name = columns.get(i);
                        Object value = ColumnValues.read(rs, i + 1, sourceColumns.get(name).kind());
                        ColumnValues.bind(insert, i + 1, targetColumns.get(name), value);
                    }
                    insert.addBatch();
                    copied++;
                    if (++pending == batchSize) {
                        insert.executeBatch();
                        pending = 0;
                    }
                }
                if (pending > 0) {
                    insert.executeBatch();
                }
            }
            target.commit();
        } catch (SQLException | RuntimeException e) {
            target.rollback();
            throw new IllegalStateException("Gagal menyalin " + table.name() + " (baris ke-" + (copied + 1) + "): "
                    + e.getMessage(), e);
        }
        return copied;
    }

    static Map<String, Column> describe(Connection connection, String table) throws SQLException {
        try (Statement st = connection.createStatement();
                ResultSet rs = st.executeQuery("SELECT * FROM " + table + " WHERE 1 = 0")) {
            return ColumnValues.columnsOf(rs.getMetaData());
        }
    }

    static long count(Connection connection, String sql) throws SQLException {
        try (Statement st = connection.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }
}
