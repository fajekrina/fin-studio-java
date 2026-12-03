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

/**
 * Tabel {@code widget_versions}. Kolom {@code is_active} dan {@code type} ada di DB tetapi tidak dimapping
 * di Python: di sini dimapping, tidak diekspos di API.
 */
@Entity
@Table(name = "widget_versions")
public class WidgetVersion extends AssignedIdEntity<String> {

    @Id
    @Column(name = "version_id", length = 26)
    private String versionId;

    @Column(name = "widget_id", nullable = false, length = 26)
    private String widgetId;

    @Column(name = "chat_message_id", length = 26)
    private String chatMessageId;

    @Column(name = "version_number", nullable = false)
    private int versionNumber;

    @Column(name = "html_content", nullable = false, length = Length.LONG32)
    private String htmlContent;

    @Column(name = "rules_sql", length = Length.LONG32)
    private String rulesSql;

    @Column(name = "created_by_user_id", nullable = false, length = 26)
    private String createdByUserId;

    @CurrentTimestamp(event = EventType.INSERT, source = SourceType.DB)
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "is_active", nullable = false)
    private boolean active = false;

    @Column(name = "type", length = 50)
    private String type;

    protected WidgetVersion() {}

    public WidgetVersion(String versionId, String widgetId, int versionNumber, String htmlContent, String rulesSql,
            String createdByUserId, String chatMessageId) {
        this.versionId = versionId;
        this.widgetId = widgetId;
        this.versionNumber = versionNumber;
        this.htmlContent = htmlContent;
        this.rulesSql = rulesSql;
        this.createdByUserId = createdByUserId;
        this.chatMessageId = chatMessageId;
    }

    public String getVersionId() { return versionId; }
    public String getWidgetId() { return widgetId; }
    public String getChatMessageId() { return chatMessageId; }
    public int getVersionNumber() { return versionNumber; }
    public String getHtmlContent() { return htmlContent; }
    public void setHtmlContent(String htmlContent) { this.htmlContent = htmlContent; }
    public String getRulesSql() { return rulesSql; }
    public void setRulesSql(String rulesSql) { this.rulesSql = rulesSql; }
    public String getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public boolean isActive() { return active; }
    public String getType() { return type; }
    @Override
    public String getId() {
        return versionId;
    }
}
