package id.co.bni.finstudio.chat.domain;

import org.hibernate.Length;
import id.co.bni.finstudio.common.persistence.AssignedIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Tabel {@code chat_messages}. {@code created_at} diisi aplikasi (user = now, assistant = now + 1 ms)
 * untuk menjaga urutan riwayat.
 */
@Entity
@Table(name = "chat_messages")
public class ChatMessage extends AssignedIdEntity<String> {

    public static final String ROLE_USER = "user";
    public static final String ROLE_ASSISTANT = "assistant";

    @Id
    @Column(name = "message_id", length = 26)
    private String messageId;

    @Column(name = "widget_id", nullable = false, length = 26)
    private String widgetId;

    @Column(name = "user_id", nullable = false, length = 26)
    private String userId;

    @Column(name = "role", nullable = false, length = 20)
    private String role;

    @Column(name = "content", nullable = false, length = Length.LONG32)
    private String content;

    /** Kolom {@code json} (bukan jsonb) di PostgreSQL. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata")
    private Map<String, Object> metadata;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected ChatMessage() {}

    public ChatMessage(String messageId, String widgetId, String userId, String role, String content,
            Map<String, Object> metadata, LocalDateTime createdAt) {
        this.messageId = messageId;
        this.widgetId = widgetId;
        this.userId = userId;
        this.role = role;
        this.content = content;
        this.metadata = metadata;
        this.createdAt = createdAt;
    }

    public String getMessageId() { return messageId; }
    public String getWidgetId() { return widgetId; }
    public String getUserId() { return userId; }
    public String getRole() { return role; }
    public String getContent() { return content; }
    public Map<String, Object> getMetadata() { return metadata; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    @Override
    public String getId() {
        return messageId;
    }
}
