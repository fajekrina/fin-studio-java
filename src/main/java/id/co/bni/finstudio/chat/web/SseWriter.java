package id.co.bni.finstudio.chat.web;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

/**
 * Menulis event SSE mentah {@code "data: " + json + "\n\n"} (bukan SseEmitter yang menulis {@code data:}
 * tanpa spasi). Thread-safe; jika client memutus koneksi, penulisan berikutnya diabaikan tanpa exception.
 */
final class SseWriter {

    private static final Logger log = LoggerFactory.getLogger(SseWriter.class);

    private final OutputStream out;
    private final JsonMapper json;
    private volatile boolean closed;

    SseWriter(OutputStream out, JsonMapper json) {
        this.out = out;
        this.json = json;
    }

    void event(Map<String, Object> payload) {
        write("data: " + json.writeValueAsString(payload) + "\n\n");
    }

    void done() {
        write("data: [DONE]\n\n");
    }

    boolean isClosed() {
        return closed;
    }

    private synchronized void write(String frame) {
        if (closed) {
            return;
        }
        try {
            out.write(frame.getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (IOException e) {
            closed = true;
            log.info("SSE client disconnected: {}", e.getMessage());
        }
    }
}
