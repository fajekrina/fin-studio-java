package id.co.bni.finstudio.llm.port;

/**
 * State per panggilan LLM. Di Python session id dan callback disimpan di objek client yang dibuat
 * per request; di Spring client adalah singleton sehingga state ini wajib dibawa lewat parameter.
 * Setelah panggilan, pemanggil membaca {@link #sessionId()} terbaru (bisa berubah karena session dibuat ulang).
 */
public final class LlmCallContext {

    private volatile String sessionId;
    private final ProcessingListener listener;

    public LlmCallContext(String sessionId, ProcessingListener listener) {
        this.sessionId = sessionId;
        this.listener = listener == null ? ProcessingListener.NOOP : listener;
    }

    public static LlmCallContext empty() {
        return new LlmCallContext(null, ProcessingListener.NOOP);
    }

    public String sessionId() {
        return sessionId;
    }

    public void sessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public ProcessingListener listener() {
        return listener;
    }
}
