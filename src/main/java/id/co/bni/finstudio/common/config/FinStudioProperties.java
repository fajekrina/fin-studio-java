package id.co.bni.finstudio.common.config;

import jakarta.validation.constraints.AssertTrue;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Pengganti {@code common/config.py} (AppConfig). Nama env var lama dipetakan di application.yml.
 */
@Validated
@ConfigurationProperties("fin-studio")
public record FinStudioProperties(
        @DefaultValue("bootstrap") String appName,
        @DefaultValue("local") Environment environment,
        @DefaultValue("false") boolean debug,
        String apiKey,
        @DefaultValue("groq") LlmProvider llmProvider,
        @DefaultValue("postgresql") SqlDialect llmSqlDialect,
        @DefaultValue("01ARZ3NDEKTSV4RRFFQ69G5FAV") String mockUserId,
        @DefaultValue Cors cors,
        @DefaultValue Groq groq,
        @DefaultValue OpenRouter openrouter,
        @DefaultValue Gemini gemini,
        @DefaultValue SqlPreview sqlPreview,
        @DefaultValue("UTC") String dbTimeZone) {

    public enum Environment { LOCAL, TEST, STAGING, PRODUCTION }

    /** STUB: LLM offline khusus development lokal (tidak ada request keluar). */
    public enum LlmProvider { GROQ, GEMINI, OPENROUTER, STUB }

    /**
     * Dialek SQL yang diminta dari LLM untuk {@code query}/{@code rules_sql}. POSTGRESQL = prompt asli tanpa tambahan;
     * ORACLE = prompt widget ditambah {@code prompts/sql-dialect-oracle.txt}. Hanya berlaku untuk provider yang
     * menerima system prompt (Groq, OpenRouter); agent Gemini mengatur prompt-nya sendiri.
     */
    public enum SqlDialect { POSTGRESQL, ORACLE }

    /** Nilai mentah: JSON array (format pydantic-settings) atau comma-separated. Lihat {@link ListValueParser}. */
    public record Cors(String origins, @DefaultValue("*") String methods, @DefaultValue("*") String headers) {}

    /** Max tokens & temperature dari GROQ dipakai untuk semua provider, sama seperti Python. */
    public record Groq(
            String apiKey,
            @DefaultValue("moonshotai/kimi-k2-instruct-0905") String model,
            @DefaultValue("4096") int maxTokensHtml,
            @DefaultValue("1024") int maxTokensConversation,
            @DefaultValue("0.7") double temperature,
            @DefaultValue("https://api.groq.com/openai/v1") String baseUrl,
            /** Default timeout SDK groq Python. */
            @DefaultValue("60s") Duration timeout) {}

    public record OpenRouter(
            String apiKey,
            @DefaultValue("moonshotai/kimi-k2-0905") String model,
            @DefaultValue("https://openrouter.ai/api/v1") String baseUrl,
            /** Default timeout SDK openai Python. */
            @DefaultValue("600s") Duration timeout) {}

    /** Tanpa default base URL: default Python adalah URL ngrok publik. */
    public record Gemini(
            String baseUrl,
            @DefaultValue("analytic_agent") String appName,
            @DefaultValue("apri") String userId,
            @DefaultValue("30s") Duration sessionTimeout,
            @DefaultValue("900s") Duration apiTimeout,
            @DefaultValue("true") boolean useSse) {}

    /**
     * SQL preview (lihat docs/packages/preview.md).
     * {@code url} kosong = memakai datasource utama (dengan peringatan); seharusnya diisi koneksi
     * dengan role DB read-only yang hanya boleh SELECT tabel data nasabah.
     */
    public record SqlPreview(
            @DefaultValue("true") boolean enabled,
            String url,
            String username,
            String password,
            /** Schema pemilik tabel (Oracle: FINSTUDIO) bila user read-only berbeda dari pemilik tabel. */
            String schema,
            @DefaultValue("5s") Duration queryTimeout,
            @DefaultValue("1000") int maxRows) {}

    /**
     * Zona waktu sesi DB untuk timestamp yang diisi aplikasi ({@code chat_messages.created_at}); harus sama dengan
     * zona waktu sesi database agar urutan riwayat lama dan baru konsisten.
     */
    public java.time.ZoneId dbTimeZoneId() {
        return dbTimeZone == null || dbTimeZone.isBlank() ? java.time.ZoneOffset.UTC : java.time.ZoneId.of(dbTimeZone);
    }

    @AssertTrue(message = "GEMINI__BASE_URL wajib diisi jika LLM_PROVIDER=gemini")
    public boolean isGeminiConfigured() {
        return llmProvider != LlmProvider.GEMINI
                || (gemini != null && gemini.baseUrl() != null && !gemini.baseUrl().isBlank());
    }
}
