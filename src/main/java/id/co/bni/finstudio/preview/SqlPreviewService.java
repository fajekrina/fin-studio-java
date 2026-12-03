package id.co.bni.finstudio.preview;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import id.co.bni.finstudio.common.config.FinStudioProperties;
import id.co.bni.finstudio.widget.application.WidgetDtos.WidgetVersionResponse;
import id.co.bni.finstudio.widget.application.WidgetService;
import jakarta.annotation.PreDestroy;
import java.sql.Date;
import java.sql.Time;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * SQL preview. Dibanding Python: koneksi read-only (role DB khusus bila dikonfigurasi),
 * transaksi read-only, satu statement saja, query timeout, dan batas baris.
 * Bentuk respons tetap {@code {success, rows, count, error}} dengan status 200 untuk semua error.
 *
 * <p>DataSource dan transaction manager dibuat internal (bukan bean) agar tidak mengganggu auto-config JPA.
 */
@Service
public class SqlPreviewService {

    private static final Logger log = LoggerFactory.getLogger(SqlPreviewService.class);

    private final WidgetService widgetService;
    private final FinStudioProperties.SqlPreview config;
    private final HikariDataSource ownDataSource;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate readOnlyTx;
    private volatile Boolean oracle;

    public SqlPreviewService(WidgetService widgetService, FinStudioProperties properties, DataSource mainDataSource) {
        this.widgetService = widgetService;
        this.config = properties.sqlPreview();
        DataSource dataSource;
        if (config.url() != null && !config.url().isBlank()) {
            HikariConfig hikari = new HikariConfig();
            hikari.setPoolName("sql-preview");
            hikari.setJdbcUrl(config.url());
            hikari.setUsername(config.username());
            hikari.setPassword(config.password());
            hikari.setReadOnly(true);
            if (config.schema() != null && !config.schema().isBlank()) {
                // Connection#setSchema: Oracle = ALTER SESSION SET CURRENT_SCHEMA, PostgreSQL = search_path.
                hikari.setSchema(config.schema().strip());
            }
            hikari.setMaximumPoolSize(5);
            hikari.setInitializationFailTimeout(-1);
            this.ownDataSource = new HikariDataSource(hikari);
            dataSource = ownDataSource;
        } else {
            if (config.enabled()) {
                log.warn("SQL preview memakai datasource utama. Set SQL_PREVIEW_DB_URL ke user DB read-only.");
            }
            this.ownDataSource = null;
            dataSource = mainDataSource;
        }
        this.jdbc = new JdbcTemplate(dataSource);
        this.jdbc.setQueryTimeout((int) Math.max(1, config.queryTimeout().toSeconds()));
        this.jdbc.setMaxRows(config.maxRows());
        DataSourceTransactionManager txManager = new DataSourceTransactionManager(dataSource);
        // Driver Oracle mengabaikan Connection#setReadOnly; SET TRANSACTION READ ONLY berlaku di Oracle dan PostgreSQL.
        txManager.setEnforceReadOnly(true);
        this.readOnlyTx = new TransactionTemplate(txManager);
        this.readOnlyTx.setReadOnly(true);
    }

    public SqlQueryResponse execute(String widgetId, String requestedSql) {
        if (!config.enabled()) {
            return SqlQueryResponse.error("SQL preview is disabled in this environment");
        }
        try {
            String sql = requestedSql;
            if (sql == null || sql.strip().isEmpty()) {
                Optional<String> fromCard;
                try {
                    Optional<WidgetVersionResponse> version = widgetService.getLatestVersion(widgetId);
                    if (version.isEmpty() || version.get().htmlContent() == null
                            || version.get().htmlContent().isEmpty()) {
                        return SqlQueryResponse.error("Widget version not found");
                    }
                    fromCard = widgetService.getActiveCardRulesSql(widgetId).filter(s -> !s.isEmpty());
                } catch (RuntimeException e) {
                    return SqlQueryResponse.error("Error fetching rules_sql: " + e.getMessage());
                }
                if (fromCard.isEmpty()) {
                    return SqlQueryResponse.error(
                            "No SQL query provided and no rules_sql found in carding_version");
                }
                sql = fromCard.get();
            }

            String trimmed = sql.strip();
            if (!trimmed.toUpperCase(Locale.ROOT).startsWith("SELECT")) {
                return SqlQueryResponse.error("Only SELECT queries are allowed");
            }
            if (hasMultipleStatements(trimmed)) {
                return SqlQueryResponse.error("Only a single SELECT statement is allowed");
            }

            // Driver Oracle menolak titik koma di akhir statement (ORA-00933/ORA-00911).
            String finalSql = stripTrailingSemicolon(trimmed);
            List<Map<String, Object>> rows = readOnlyTx.execute(status -> jdbc.queryForList(finalSql));
            boolean foldLabels = isOracle();
            List<Map<String, Object>> normalized = rows == null ? List.of()
                    : rows.stream().map(row -> normalizeRow(row, foldLabels)).toList();
            return new SqlQueryResponse(true, normalized, normalized.size(), null);
        } catch (RuntimeException e) {
            Throwable cause = NestedExceptionUtils.getMostSpecificCause(e);
            return SqlQueryResponse.error(cause.getMessage() != null ? cause.getMessage() : cause.toString());
        }
    }

    /** Titik koma yang diikuti teks lain = lebih dari satu statement. */
    static boolean hasMultipleStatements(String sql) {
        String withoutTrailing = sql.replaceAll(";\\s*$", "");
        return withoutTrailing.contains(";");
    }

    static String stripTrailingSemicolon(String sql) {
        return sql.replaceAll("[;\\s]+$", "");
    }

    /** Dicek sekali saat query pertama (bukan di konstruktor, agar start aplikasi tidak bergantung pada DB preview). */
    private boolean isOracle() {
        Boolean cached = oracle;
        if (cached == null) {
            String product = jdbc.execute((ConnectionCallback<String>) c -> c.getMetaData().getDatabaseProductName());
            cached = product != null && product.toLowerCase(Locale.ROOT).contains("oracle");
            oracle = cached;
        }
        return cached;
    }

    /**
     * Tipe JDBC dikonversi ke nilai yang ramah JSON (tanggal ISO; tipe khusus driver menjadi string).
     * Oracle mengembalikan nama kolom tanpa kutip dalam HURUF BESAR; diubah ke huruf kecil agar sama dengan
     * PostgreSQL. Alias berkutip dengan huruf campuran ({@code AS "Total"}) dibiarkan.
     */
    static Map<String, Object> normalizeRow(Map<String, Object> row, boolean foldUpperCaseLabels) {
        Map<String, Object> out = new LinkedHashMap<>();
        row.forEach((key, value) -> {
            String label = foldUpperCaseLabels && key.equals(key.toUpperCase(Locale.ROOT))
                    ? key.toLowerCase(Locale.ROOT) : key;
            out.put(label, normalizeValue(value));
        });
        return out;
    }

    private static Object normalizeValue(Object value) {
        if (value == null || value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime();
        }
        if (value instanceof Date date) {
            return date.toLocalDate();
        }
        if (value instanceof Time time) {
            return time.toLocalTime();
        }
        if (value instanceof java.time.temporal.Temporal) {
            return value;
        }
        return value.toString();
    }

    @PreDestroy
    void close() {
        if (ownDataSource != null) {
            ownDataSource.close();
        }
    }

    public record SqlQueryResponse(boolean success, List<Map<String, Object>> rows, int count, String error) {

        static SqlQueryResponse error(String message) {
            return new SqlQueryResponse(false, List.of(), 0, message);
        }
    }
}
