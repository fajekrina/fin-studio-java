package id.co.bni.finstudio.tools.oraclemigrate;

import java.io.StringReader;
import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Membaca, mengikat (bind), dan menormalkan nilai kolom secara seragam untuk PostgreSQL dan Oracle.
 * Jenis kolom ditentukan dari metadata JDBC masing-masing database.
 */
final class ColumnValues {

    /** Penanda NULL di bentuk kanonik. String kosong disamakan dengan NULL karena Oracle menyimpannya sebagai NULL. */
    static final String NULL = "∅";

    private static final JsonMapper SORTED_JSON = JsonMapper.builder()
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();

    enum Kind { STRING, CLOB, JSON, BOOLEAN, TIMESTAMP, TIMESTAMP_TZ, NUMBER, OTHER }

    record Column(String name, Kind kind, boolean nullable) {}

    private ColumnValues() {}

    static Kind kindOf(int jdbcType, String typeName) {
        String t = typeName == null ? "" : typeName.toLowerCase(Locale.ROOT);
        if (t.equals("json") || t.equals("jsonb")) {
            return Kind.JSON;
        }
        if (t.equals("bool") || t.equals("boolean") || jdbcType == Types.BOOLEAN || jdbcType == Types.BIT) {
            return Kind.BOOLEAN;
        }
        if (t.equals("timestamptz") || t.contains("with time zone") || jdbcType == Types.TIMESTAMP_WITH_TIMEZONE) {
            return Kind.TIMESTAMP_TZ;
        }
        if (jdbcType == Types.TIMESTAMP || t.startsWith("timestamp")) {
            return Kind.TIMESTAMP;
        }
        if (jdbcType == Types.CLOB || jdbcType == Types.NCLOB || t.equals("clob") || t.equals("nclob")) {
            return Kind.CLOB;
        }
        switch (jdbcType) {
            case Types.NUMERIC, Types.DECIMAL, Types.INTEGER, Types.BIGINT, Types.SMALLINT, Types.TINYINT,
                    Types.DOUBLE, Types.FLOAT, Types.REAL -> {
                return Kind.NUMBER;
            }
            case Types.VARCHAR, Types.NVARCHAR, Types.CHAR, Types.NCHAR, Types.LONGVARCHAR, Types.LONGNVARCHAR -> {
                return Kind.STRING;
            }
            default -> {
                return t.equals("text") ? Kind.STRING : Kind.OTHER;
            }
        }
    }

    /** Kolom hasil {@code SELECT * FROM t WHERE 1 = 0}, nama dalam huruf kecil. */
    static Map<String, Column> columnsOf(ResultSetMetaData md) throws SQLException {
        Map<String, Column> columns = new LinkedHashMap<>();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            String name = md.getColumnName(i).toLowerCase(Locale.ROOT);
            columns.put(name, new Column(name, kindOf(md.getColumnType(i), md.getColumnTypeName(i)),
                    md.isNullable(i) != ResultSetMetaData.columnNoNulls));
        }
        return columns;
    }

    static Object read(ResultSet rs, int index, Kind kind) throws SQLException {
        return switch (kind) {
            case BOOLEAN -> {
                boolean value = rs.getBoolean(index);
                yield rs.wasNull() ? null : value;
            }
            case TIMESTAMP_TZ -> rs.getObject(index, OffsetDateTime.class);
            case TIMESTAMP -> rs.getObject(index, LocalDateTime.class);
            case NUMBER -> rs.getBigDecimal(index);
            case STRING, CLOB, JSON, OTHER -> rs.getString(index);
        };
    }

    static void bind(PreparedStatement ps, int index, Column target, Object value) throws SQLException {
        if (value == null || (value instanceof String s && s.isEmpty())) {
            ps.setNull(index, sqlTypeFor(target.kind()));
            return;
        }
        switch (target.kind()) {
            case BOOLEAN -> ps.setBoolean(index, toBoolean(value));
            case NUMBER -> {
                if (value instanceof Boolean b) {
                    ps.setInt(index, b ? 1 : 0); // Oracle < 23: boolean disimpan sebagai NUMBER(1,0)
                } else {
                    ps.setBigDecimal(index, new BigDecimal(value.toString()));
                }
            }
            case TIMESTAMP -> ps.setObject(index, value instanceof OffsetDateTime odt
                    ? odt.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime() : value);
            case TIMESTAMP_TZ -> ps.setObject(index, value instanceof LocalDateTime ldt
                    ? ldt.atOffset(ZoneOffset.UTC) : value);
            case CLOB, JSON -> {
                String s = value.toString();
                if (s.length() <= 4000) {
                    ps.setString(index, s);
                } else {
                    ps.setCharacterStream(index, new StringReader(s), s.length());
                }
            }
            case STRING, OTHER -> ps.setString(index, value.toString());
        }
    }

    private static int sqlTypeFor(Kind kind) {
        return switch (kind) {
            case BOOLEAN -> Types.BOOLEAN;
            case NUMBER -> Types.NUMERIC;
            case TIMESTAMP -> Types.TIMESTAMP;
            case TIMESTAMP_TZ -> Types.TIMESTAMP_WITH_TIMEZONE;
            case CLOB -> Types.CLOB;
            case STRING, JSON, OTHER -> Types.VARCHAR;
        };
    }

    static boolean toBoolean(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof Number n) {
            return n.intValue() != 0;
        }
        String s = value.toString().strip().toLowerCase(Locale.ROOT);
        return s.equals("true") || s.equals("t") || s.equals("1") || s.equals("y");
    }

    /**
     * Bentuk kanonik untuk membandingkan nilai dari dua database: NULL dan "" sama; angka tanpa nol di belakang;
     * waktu dalam presisi mikrodetik (timestamptz sebagai instant UTC); JSON dengan key terurut.
     */
    static String canonical(Object value, boolean asBoolean, boolean asJson) {
        if (value == null || (value instanceof String s && s.isEmpty())) {
            return NULL;
        }
        if (asBoolean) {
            return Boolean.toString(toBoolean(value));
        }
        if (value instanceof BigDecimal d) {
            return d.signum() == 0 ? "0" : d.stripTrailingZeros().toPlainString();
        }
        if (value instanceof Number n) {
            return canonical(new BigDecimal(n.toString()), false, false);
        }
        if (value instanceof OffsetDateTime odt) {
            return odt.toInstant().truncatedTo(ChronoUnit.MICROS).toString();
        }
        if (value instanceof LocalDateTime ldt) {
            return ldt.truncatedTo(ChronoUnit.MICROS).toString();
        }
        String text = value.toString();
        return asJson ? canonicalJson(text) : text;
    }

    static String canonicalJson(String json) {
        try {
            Object tree = SORTED_JSON.readValue(json, Object.class);
            return SORTED_JSON.writeValueAsString(tree);
        } catch (JacksonException e) {
            return "INVALID_JSON:" + json;
        }
    }

    /** Kolom yang ada di kedua sisi, mengikuti urutan kolom target. */
    static List<String> commonColumns(Map<String, Column> source, Map<String, Column> target) {
        List<String> names = new ArrayList<>();
        for (String name : target.keySet()) {
            if (source.containsKey(name)) {
                names.add(name);
            }
        }
        return names;
    }
}
