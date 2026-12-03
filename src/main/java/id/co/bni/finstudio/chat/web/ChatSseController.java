package id.co.bni.finstudio.chat.web;

import id.co.bni.finstudio.chat.application.ChatDtos.ChatSendRequest;
import id.co.bni.finstudio.chat.application.ChatDtos.ChatSendResponse;
import id.co.bni.finstudio.chat.application.ChatService;
import id.co.bni.finstudio.common.error.TypedException;
import id.co.bni.finstudio.common.web.CurrentUser;
import id.co.bni.finstudio.llm.port.ProcessingListener;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import tools.jackson.databind.json.JsonMapper;

/**
 * Setara {@code http_app/routes/api/chat_sse.py}. Format wire identik dengan Python:
 * status 201, event {@code processing}* lalu {@code response}, diakhiri {@code data: [DONE]};
 * saat error satu event {@code {"error", "type"}} tanpa [DONE]. Event processing dikirim langsung dari callback
 * (tanpa polling 50 ms).
 */
@RestController
@RequestMapping("/api/chat-sse")
public class ChatSseController {

    private static final Logger log = LoggerFactory.getLogger(ChatSseController.class);
    private static final MediaType EVENT_STREAM_UTF8 = MediaType.parseMediaType("text/event-stream; charset=utf-8");

    private final ChatService chatService;
    private final CurrentUser currentUser;
    private final JsonMapper json;

    public ChatSseController(ChatService chatService, CurrentUser currentUser, JsonMapper json) {
        this.chatService = chatService;
        this.currentUser = currentUser;
        this.json = json;
    }

    @PostMapping("/widgets")
    public ResponseEntity<StreamingResponseBody> createWidgetAndSend(@Valid @RequestBody ChatSendRequest request) {
        String userId = currentUser.id();
        return stream(listener -> chatService.createWidgetAndSend(userId, request.content(), listener));
    }

    @PostMapping("/widgets/{widgetId}/send")
    public ResponseEntity<StreamingResponseBody> send(@PathVariable String widgetId,
            @Valid @RequestBody ChatSendRequest request) {
        String userId = currentUser.id();
        return stream(listener -> chatService.sendMessage(userId, widgetId, request.content(), listener));
    }

    private ResponseEntity<StreamingResponseBody> stream(Function<ProcessingListener, ChatSendResponse> work) {
        StreamingResponseBody body = out -> {
            SseWriter writer = new SseWriter(out, json);
            ProcessingListener listener = (agent, content, processingTime) ->
                    writer.event(processingEvent(content, processingTime));
            try {
                ChatSendResponse response = work.apply(listener);
                writer.event(responseEvent(response));
                writer.done();
            } catch (RuntimeException e) {
                log.error("SSE chat failed: {}", e.toString(), e);
                Map<String, Object> error = new LinkedHashMap<>();
                error.put("error", e.getMessage() != null ? e.getMessage() : "");
                error.put("type", TypedException.typeOf(e));
                writer.event(error);
            }
        };
        return ResponseEntity.status(HttpStatus.CREATED)
                .contentType(EVENT_STREAM_UTF8)
                .header("Cache-Control", "no-cache")
                .header("Connection", "keep-alive")
                .header("X-Accel-Buffering", "no")
                .body(body);
    }

    static Map<String, Object> processingEvent(String content, String processingTime) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("type", "processing");
        event.put("content", "..." + content);
        event.put("html", null);
        event.put("query", null);
        event.put("card", null);
        event.put("processing", true);
        event.put("processing_time", processingTime);
        return event;
    }

    static Map<String, Object> responseEvent(ChatSendResponse response) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("type", "response");
        event.put("content", response.content());
        event.put("html", response.html());
        event.put("card", response.card());
        event.put("query", response.query());
        event.put("widget_id", response.widgetId());
        event.put("llm_provider", response.llmProvider());
        event.put("processing", false);
        return event;
    }
}
