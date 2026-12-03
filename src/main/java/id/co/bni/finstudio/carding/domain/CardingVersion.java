package id.co.bni.finstudio.carding.domain;

import org.hibernate.Length;
import id.co.bni.finstudio.common.persistence.AssignedIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.Map;
import org.hibernate.annotations.CurrentTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SourceType;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;

/** Tabel {@code carding_version}: konten kartu (JSONB) per widget; maksimal satu yang aktif per widget. */
@Entity
@Table(name = "carding_version")
public class CardingVersion extends AssignedIdEntity<String> {

    @Id
    @Column(name = "carding_id", length = 26)
    private String cardingId;

    @Column(name = "widget_id", nullable = false, length = 26)
    private String widgetId;

    @Column(name = "chat_message_id", length = 26)
    private String chatMessageId;

    @Column(name = "version_number", nullable = false)
    private int versionNumber;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "json_content")
    private Map<String, Object> jsonContent;

    @Column(name = "rules_sql", length = Length.LONG32)
    private String rulesSql;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "created_by_user_id", nullable = false, length = 26)
    private String createdByUserId;

    /** timestamptz; tidak pernah diekspos di API. */
    @CurrentTimestamp(event = EventType.INSERT, source = SourceType.DB)
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected CardingVersion() {}

    public CardingVersion(String cardingId, String widgetId, int versionNumber, Map<String, Object> jsonContent,
            String rulesSql, boolean active, String createdByUserId, String chatMessageId) {
        this.cardingId = cardingId;
        this.widgetId = widgetId;
        this.versionNumber = versionNumber;
        this.jsonContent = jsonContent;
        this.rulesSql = rulesSql;
        this.active = active;
        this.createdByUserId = createdByUserId;
        this.chatMessageId = chatMessageId;
    }

    public String getCardingId() { return cardingId; }
    public String getWidgetId() { return widgetId; }
    public int getVersionNumber() { return versionNumber; }
    public Map<String, Object> getJsonContent() { return jsonContent; }
    public void setJsonContent(Map<String, Object> jsonContent) { this.jsonContent = jsonContent; }
    public String getRulesSql() { return rulesSql; }
    public void setRulesSql(String rulesSql) { this.rulesSql = rulesSql; }
    public boolean isActive() { return active; }
    @Override
    public String getId() {
        return cardingId;
    }
}
