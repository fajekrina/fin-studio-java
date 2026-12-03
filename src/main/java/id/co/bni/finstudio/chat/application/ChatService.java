package id.co.bni.finstudio.chat.application;

import id.co.bni.finstudio.chat.application.ChatDtos.ChatHistory;
import id.co.bni.finstudio.chat.application.ChatDtos.ChatMessageResponse;
import id.co.bni.finstudio.chat.application.ChatDtos.ChatSendResponse;
import id.co.bni.finstudio.chat.domain.ChatMessage;
import id.co.bni.finstudio.chat.domain.ChatMessageRepository;
import id.co.bni.finstudio.common.config.FinStudioProperties;
import id.co.bni.finstudio.common.error.TypedException;
import id.co.bni.finstudio.common.id.UlidGenerator;
import id.co.bni.finstudio.llm.application.GenerateResponse;
import id.co.bni.finstudio.llm.application.LlmService;
import id.co.bni.finstudio.llm.port.LlmCallContext;
import id.co.bni.finstudio.llm.port.LlmClient;
import id.co.bni.finstudio.llm.port.ProcessingListener;
import id.co.bni.finstudio.widget.domain.Widget;
import id.co.bni.finstudio.widget.domain.WidgetRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Setara {@code domains/chat/_service.py}. Pesan disimpan sinkron (tanpa Dramatiq/Redis) dan koneksi DB tidak
 * ditahan selama panggilan LLM: (1) baca widget dalam transaksi singkat, (2) panggil LLM di luar transaksi,
 * (3) satu transaksi singkat untuk widget baru + 2 pesan + update session. Jika LLM gagal, tidak ada yang tersimpan.
 */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    private final ChatMessageRepository messages;
    private final WidgetRepository widgets;
    private final LlmService llm;
    private final TransactionTemplate writeTx;
    private final TransactionTemplate readTx;
    private final FinStudioProperties properties;
    private Clock clock = Clock.systemUTC();

    public ChatService(ChatMessageRepository messages, WidgetRepository widgets, LlmService llm,
            PlatformTransactionManager transactionManager, FinStudioProperties properties) {
        this.messages = messages;
        this.widgets = widgets;
        this.llm = llm;
        this.properties = properties;
        this.writeTx = new TransactionTemplate(transactionManager);
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
    }

    /** Untuk test. */
    void setClock(Clock clock) {
        this.clock = clock;
    }

    /** Pesan pertama: buat widget baru (draft) lalu kirim pesan. */
    public ChatSendResponse createWidgetAndSend(String userId, String content, ProcessingListener listener) {
        String sessionId = null;
        LlmClient client = llm.client();
        if (client.supportsSessions()) {
            try {
                sessionId = client.ensureSession(LlmCallContext.empty());
            } catch (RuntimeException e) {
                log.warn("Failed to create Gemini session: {}", e.getMessage());
            }
        }
        Widget draft = new Widget(UlidGenerator.newId(), userId, "Widget " + codePoints(content, 30) + "...",
                codePoints(content, 100), Widget.STATUS_DRAFT, sessionId);
        return send(userId, draft, true, content, listener);
    }

    /** Pesan berikutnya ke widget yang ada. Widget tidak ada: 500 generik di REST, sama seperti Python. */
    public ChatSendResponse sendMessage(String userId, String widgetId, String content, ProcessingListener listener) {
        Widget widget = readTx.execute(status -> widgets.findActiveById(widgetId)).orElseThrow(
                () -> new TypedException("ValueError", "Widget " + widgetId + " not found"));
        return send(userId, widget, false, content, listener);
    }

    private ChatSendResponse send(String userId, Widget widget, boolean isNew, String content,
            ProcessingListener listener) {
        LlmCallContext context = new LlmCallContext(widget.getGeminiSessionId(), listener);
        GenerateResponse response = llm.generate(content, context);
        if (response.content() == null || response.content().isEmpty()) {
            // Oracle menyimpan "" sebagai NULL dan chat_messages.content NOT NULL: diperlakukan sebagai error LLM,
            // sama seperti respons kosong dari provider (docs/database.md).
            throw new TypedException("ValueError", "LLM returned empty content");
        }
        String newSessionId = llm.client().supportsSessions() ? context.sessionId() : null;

        LocalDateTime userCreatedAt = LocalDateTime.now(clock.withZone(properties.dbTimeZoneId()));
        LocalDateTime assistantCreatedAt = userCreatedAt.plus(1, ChronoUnit.MILLIS);

        writeTx.executeWithoutResult(status -> {
            Widget target = isNew ? widget : widgets.findById(widget.getWidgetId()).orElseThrow(
                    () -> new TypedException("ValueError", "Widget " + widget.getWidgetId() + " not found"));
            boolean sessionChanged = newSessionId != null && !newSessionId.isEmpty()
                    && !newSessionId.equals(target.getGeminiSessionId());
            if (sessionChanged) {
                target.setGeminiSessionId(newSessionId);
            }
            if (isNew || sessionChanged) {
                widgets.saveAndFlush(target);
            }
            messages.save(new ChatMessage(UlidGenerator.newId(), target.getWidgetId(), userId,
                    ChatMessage.ROLE_USER, content, new LinkedHashMap<>(), userCreatedAt));
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("html", response.html());
            metadata.put("card", response.card());
            metadata.put("query", response.query());
            messages.save(new ChatMessage(UlidGenerator.newId(), target.getWidgetId(), userId,
                    ChatMessage.ROLE_ASSISTANT, response.content(), metadata, assistantCreatedAt));
            messages.flush();
        });

        return new ChatSendResponse(response.content(), response.html(), response.card(), response.query(),
                widget.getWidgetId(), llm.providerName());
    }

    /** Hanya pesan terakhir yang punya html/query yang mempertahankan nilainya; lainnya di-null-kan. */
    public ChatHistory getChatHistory(String widgetId) {
        List<ChatMessageResponse> history = readTx.execute(status ->
                messages.findByWidgetIdOrderByCreatedAtAsc(widgetId).stream().map(ChatMessageResponse::from).toList());
        int latestHtml = -1;
        int latestQuery = -1;
        for (int i = history.size() - 1; i >= 0; i--) {
            Map<String, Object> metadata = history.get(i).metadata();
            if (latestHtml == -1 && metadata != null && truthy(metadata.get("html"))) {
                latestHtml = i;
            }
            if (latestQuery == -1 && metadata != null && truthy(metadata.get("query"))) {
                latestQuery = i;
            }
            if (latestHtml != -1 && latestQuery != -1) {
                break;
            }
        }
        for (int i = 0; i < history.size(); i++) {
            Map<String, Object> metadata = history.get(i).metadata();
            if (metadata == null || metadata.isEmpty()) {
                continue;
            }
            if (i != latestHtml && metadata.containsKey("html")) {
                metadata.put("html", null);
            }
            if (i != latestQuery && metadata.containsKey("query")) {
                metadata.put("query", null);
            }
        }
        return new ChatHistory(widgetId, history);
    }

    public Optional<ChatMessageResponse> getMessage(String messageId) {
        return readTx.execute(status -> messages.findById(messageId).map(ChatMessageResponse::from));
    }

    public int deleteChatHistory(String widgetId) {
        Integer deleted = writeTx.execute(status -> messages.deleteByWidget(widgetId));
        return deleted == null ? 0 : deleted;
    }

    /** {@code content[:n]} Python dihitung per code point. */
    static String codePoints(String text, int n) {
        int end = text.codePointCount(0, text.length()) <= n ? text.length() : text.offsetByCodePoints(0, n);
        return text.substring(0, end);
    }

    /** Truthiness Python. */
    static boolean truthy(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof String s) {
            return !s.isEmpty();
        }
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof Number number) {
            return number.doubleValue() != 0.0;
        }
        if (value instanceof Collection<?> collection) {
            return !collection.isEmpty();
        }
        if (value instanceof Map<?, ?> map) {
            return !map.isEmpty();
        }
        return true;
    }
}
