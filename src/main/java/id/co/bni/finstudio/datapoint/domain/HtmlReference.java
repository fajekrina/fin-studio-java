package id.co.bni.finstudio.datapoint.domain;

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

/** Tabel {@code html_references}: contoh komponen HTML untuk konteks LLM. */
@Entity
@Table(name = "html_references")
public class HtmlReference extends AssignedIdEntity<String> {

    @Id
    @Column(name = "html_reference_id", length = 26)
    private String htmlReferenceId;

    @Column(name = "data_point_code", nullable = false, length = 100)
    private String dataPointCode;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "html_content", nullable = false, length = Length.LONG32)
    private String htmlContent;

    @Column(name = "css_content", length = Length.LONG32)
    private String cssContent;

    @Column(name = "js_content", length = Length.LONG32)
    private String jsContent;

    @Column(name = "description", length = Length.LONG32)
    private String description;

    @Column(name = "preview_image_url", length = 500)
    private String previewImageUrl;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @CurrentTimestamp(event = EventType.INSERT, source = SourceType.DB)
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @CurrentTimestamp(event = {EventType.INSERT, EventType.UPDATE}, source = SourceType.DB)
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected HtmlReference() {}

    public HtmlReference(String htmlReferenceId, String dataPointCode, String name, String htmlContent,
            String cssContent, String jsContent, String description, String previewImageUrl) {
        this.htmlReferenceId = htmlReferenceId;
        this.dataPointCode = dataPointCode;
        this.name = name;
        this.htmlContent = htmlContent;
        this.cssContent = cssContent;
        this.jsContent = jsContent;
        this.description = description;
        this.previewImageUrl = previewImageUrl;
    }

    public String getHtmlReferenceId() { return htmlReferenceId; }
    public String getDataPointCode() { return dataPointCode; }
    public String getName() { return name; }
    public String getHtmlContent() { return htmlContent; }
    public String getCssContent() { return cssContent; }
    public String getJsContent() { return jsContent; }
    public String getDescription() { return description; }
    public String getPreviewImageUrl() { return previewImageUrl; }
    public boolean isActive() { return active; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    @Override
    public String getId() {
        return htmlReferenceId;
    }
}
