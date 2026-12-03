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

/** Tabel {@code api_references}: contoh API untuk konteks LLM. */
@Entity
@Table(name = "api_references")
public class ApiReference extends AssignedIdEntity<String> {

    @Id
    @Column(name = "api_reference_id", length = 26)
    private String apiReferenceId;

    @Column(name = "data_point_code", nullable = false, length = 100)
    private String dataPointCode;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "uri", nullable = false, length = 500)
    private String uri;

    @Column(name = "http_method", nullable = false, length = 10)
    private String httpMethod;

    @Column(name = "request_example", length = Length.LONG32)
    private String requestExample;

    @Column(name = "response_example", nullable = false, length = Length.LONG32)
    private String responseExample;

    @Column(name = "description", length = Length.LONG32)
    private String description;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @CurrentTimestamp(event = EventType.INSERT, source = SourceType.DB)
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @CurrentTimestamp(event = {EventType.INSERT, EventType.UPDATE}, source = SourceType.DB)
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected ApiReference() {}

    public ApiReference(String apiReferenceId, String dataPointCode, String name, String uri, String httpMethod,
            String requestExample, String responseExample, String description) {
        this.apiReferenceId = apiReferenceId;
        this.dataPointCode = dataPointCode;
        this.name = name;
        this.uri = uri;
        this.httpMethod = httpMethod;
        this.requestExample = requestExample;
        this.responseExample = responseExample;
        this.description = description;
    }

    public String getApiReferenceId() { return apiReferenceId; }
    public String getDataPointCode() { return dataPointCode; }
    public String getName() { return name; }
    public String getUri() { return uri; }
    public String getHttpMethod() { return httpMethod; }
    public String getRequestExample() { return requestExample; }
    public String getResponseExample() { return responseExample; }
    public String getDescription() { return description; }
    public boolean isActive() { return active; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    @Override
    public String getId() {
        return apiReferenceId;
    }
}
