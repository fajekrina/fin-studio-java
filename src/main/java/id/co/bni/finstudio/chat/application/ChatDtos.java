package id.co.bni.finstudio.chat.application;

import static id.co.bni.finstudio.common.error.ValidationMessages.NON_EMPTY;

import id.co.bni.finstudio.chat.domain.ChatMessage;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Setara {@code domains/chat/dto.py}. */
public final class ChatDtos {

    private ChatDtos() {}

    public record ChatSendRequest(@NotNull @Size(min = 1, message = NON_EMPTY) String content) {}

    /** {content, html, card, query, widget_id, llm_provider}; field null tetap ditulis. */
    public record ChatSendResponse(String content, String html, Map<String, Object> card, String query,
            String widgetId, String llmProvider) {}

    public record ChatMessageResponse(String messageId, String widgetId, String userId, String role, String content,
            Map<String, Object> metadata, LocalDateTime createdAt) {

        /** Metadata disalin agar perubahan untuk respons tidak ikut tersimpan ke entity. */
        public static ChatMessageResponse from(ChatMessage m) {
            Map<String, Object> metadata = m.getMetadata() == null ? null : new LinkedHashMap<>(m.getMetadata());
            return new ChatMessageResponse(m.getMessageId(), m.getWidgetId(), m.getUserId(), m.getRole(),
                    m.getContent(), metadata, m.getCreatedAt());
        }
    }

    public record ChatHistory(String widgetId, List<ChatMessageResponse> messages) {}
}
