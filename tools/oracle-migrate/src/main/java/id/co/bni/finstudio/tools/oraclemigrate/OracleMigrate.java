package id.co.bni.finstudio.tools.oraclemigrate;

import java.io.PrintStream;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;

/**
 * Alat salin data fin-studio dari PostgreSQL ke Oracle.
 *
 * <pre>
 * .\gradlew.bat oracleMigrate --args="audit"            string kosong per kolom di PostgreSQL
 * .\gradlew.bat oracleMigrate --args="copy [--truncate]" salin semua tabel, lalu verify
 * .\gradlew.bat oracleMigrate --args="verify"           bandingkan isi PostgreSQL dan Oracle per baris
 * .\gradlew.bat oracleMigrate --args="rules-sql"        uji rules_sql kartu aktif di Oracle
 * </pre>
 *
 * Koneksi dari env var (atau {@code .env}): {@code SRC_DB_URL/_USERNAME/_PASSWORD} (PostgreSQL),
 * {@code TGT_DB_URL/_USERNAME/_PASSWORD} (Oracle), opsional {@code RULES_DB_*} + {@code RULES_DB_SCHEMA}
 * (Oracle read-only untuk {@code rules-sql}).
 *
 * <p>Exit code: 0 berhasil, 1 ada selisih/blocker/gagal, 2 argumen salah.
 */
public final class OracleMigrate {

    private static final String POSTGRES = "jdbc:postgresql:";
    private static final String ORACLE = "jdbc:oracle:";
    private static final int BATCH_SIZE = 500;

    private OracleMigrate() {}

    public static void main(String[] args) {
        System.exit(run(args, new Env(Path.of(".env"), System.getenv()), System.out));
    }

    static int run(String[] args, Env env, PrintStream out) {
        if (args.length == 0) {
            usage(out);
            return 2;
        }
        List<String> flags = Arrays.asList(args).subList(1, args.length);
        try {
            return switch (args[0]) {
                case "audit" -> audit(env, out);
                case "copy" -> copy(env, out, flags.contains("--truncate"));
                case "verify" -> verify(env, out);
                case "rules-sql" -> rulesSql(env, out);
                default -> {
                    usage(out);
                    yield 2;
                }
            };
        } catch (IllegalArgumentException e) {
            out.println("ERROR: " + e.getMessage());
            return 2;
        } catch (SQLException | IllegalStateException e) {
            out.println("GAGAL: " + e.getMessage());
            return 1;
        }
    }

    private static int audit(Env env, PrintStream out) throws SQLException {
        try (Connection source = env.connect("SRC_DB", POSTGRES)) {
            boolean blocker = DataTransfer.auditEmptyStrings(source, out).stream()
                    .anyMatch(DataTransfer.EmptyStringCount::notNull);
            out.println(blocker
                    ? "\nAda BLOCKER: string kosong di kolom NOT NULL akan ditolak Oracle (ORA-01400)."
                    : "\nTidak ada blocker.");
            return blocker ? 1 : 0;
        }
    }

    private static int copy(Env env, PrintStream out, boolean truncate) throws SQLException {
        try (Connection source = env.connect("SRC_DB", POSTGRES);
                Connection target = env.connect("TGT_DB", ORACLE)) {
            new DataTransfer(source, target, out, BATCH_SIZE).copy(truncate);
            out.println("\nVerifikasi:");
            source.setAutoCommit(true);
            target.setAutoCommit(true);
            return new DataVerifier(source, target, out).verify() ? 0 : 1;
        }
    }

    private static int verify(Env env, PrintStream out) throws SQLException {
        try (Connection source = env.connect("SRC_DB", POSTGRES);
                Connection target = env.connect("TGT_DB", ORACLE)) {
            return new DataVerifier(source, target, out).verify() ? 0 : 1;
        }
    }

    /** rules_sql dibaca dari PostgreSQL bila SRC_DB di-set, selain itu dari Oracle target. */
    private static int rulesSql(Env env, PrintStream out) throws SQLException {
        String runner = env.has("RULES_DB") ? "RULES_DB" : "TGT_DB";
        try (Connection oracle = env.connect(runner, ORACLE)) {
            if (runner.equals("RULES_DB")) {
                String schema = env.get("RULES_DB_SCHEMA").orElse(null);
                if (schema != null) {
                    oracle.setSchema(schema);
                }
            }
            List<RulesSqlCheck.Entry> entries;
            if (env.has("SRC_DB")) {
                try (Connection source = env.connect("SRC_DB", POSTGRES)) {
                    entries = new RulesSqlCheck(source, oracle, out).run();
                }
            } else {
                entries = new RulesSqlCheck(oracle, oracle, out).run();
            }
            return entries.stream().anyMatch(e -> e.status() != RulesSqlCheck.Status.OK) ? 1 : 0;
        }
    }

    private static void usage(PrintStream out) {
        out.println("""
                Pemakaian: oracleMigrate <audit|copy [--truncate]|verify|rules-sql>
                Env var (atau .env): SRC_DB_URL/_USERNAME/_PASSWORD (PostgreSQL),
                                     TGT_DB_URL/_USERNAME/_PASSWORD (Oracle),
                                     RULES_DB_URL/_USERNAME/_PASSWORD/_SCHEMA (opsional, Oracle read-only)""");
    }
}
