package id.co.bni.finstudio.widget.domain;

import org.hibernate.Length;
import id.co.bni.finstudio.common.persistence.AssignedIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.CurrentTimestamp;
import org.hibernate.annotations.SourceType;
import org.hibernate.generator.EventType;

/** Tabel {@code widgets}. Status: draft | published | archived | deleted (soft delete). */
@Entity
@Table(name = "widgets")
public class Widget extends AssignedIdEntity<String> {

    public static final String STATUS_DRAFT = "draft";
    public static final String STATUS_ARCHIVED = "archived";
    public static final String STATUS_DELETED = "deleted";

    @Id
    @Column(name = "widget_id", length = 26)
    private String widgetId;

    @Column(name = "user_id", nullable = false, length = 26)
    private String userId;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "description", length = Length.LONG32)
    private String description;

    @Column(name = "status", nullable = false, length = 50)
    private String status = STATUS_DRAFT;

    @Column(name = "current_version_id", length = 26)
    private String currentVersionId;

    @Column(name = "gemini_session_id")
    private String geminiSessionId;

    @CurrentTimestamp(event = EventType.INSERT, source = SourceType.DB)
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @CurrentTimestamp(event = {EventType.INSERT, EventType.UPDATE}, source = SourceType.DB)
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected Widget() {}

    public Widget(String widgetId, String userId, String name, String description, String status,
            String geminiSessionId) {
        this.widgetId = widgetId;
        this.userId = userId;
        this.name = name;
        this.description = description;
        this.status = status;
        this.geminiSessionId = geminiSessionId;
    }

    public String getWidgetId() { return widgetId; }
    public String getUserId() { return userId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getCurrentVersionId() { return currentVersionId; }
    public void setCurrentVersionId(String currentVersionId) { this.currentVersionId = currentVersionId; }
    public String getGeminiSessionId() { return geminiSessionId; }
    public void setGeminiSessionId(String geminiSessionId) { this.geminiSessionId = geminiSessionId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    @Override
    public String getId() {
        return widgetId;
    }
}
