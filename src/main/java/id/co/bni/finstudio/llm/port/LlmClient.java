package id.co.bni.finstudio.llm.port;

import java.util.List;

/**
 * Port LLM, setara {@code LLMClientInterface} Python. Implementasi wajib stateless (singleton).
 * {@link #complete} mengembalikan teks mentah; parsing JSON dilakukan di LlmService.
 */
public interface LlmClient {

    /** Nama provider untuk field {@code llm_provider}: groq | gemini | openrouter. */
    String providerName();

    String complete(List<LlmMessage> messages, int maxTokens, double temperature, LlmCallContext context);

    /** Python: {@code hasattr(client, '_ensure_session')}. Hanya client Gemini. */
    default boolean supportsSessions() {
        return false;
    }

    /** Pastikan session valid (cek lalu buat baru bila perlu); hasilnya juga disimpan ke context. */
    default String ensureSession(LlmCallContext context) {
        throw new UnsupportedOperationException(providerName() + " does not support sessions");
    }
}
