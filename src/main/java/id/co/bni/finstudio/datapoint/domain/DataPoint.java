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

/** Tabel {@code data_points}: katalog @mention. */
@Entity
@Table(name = "data_points")
public class DataPoint extends AssignedIdEntity<String> {

    @Id
    @Column(name = "data_point_code", length = 100)
    private String dataPointCode;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "description", length = Length.LONG32)
    private String description;

    @Column(name = "category", length = 50)
    private String category;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @CurrentTimestamp(event = EventType.INSERT, source = SourceType.DB)
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @CurrentTimestamp(event = {EventType.INSERT, EventType.UPDATE}, source = SourceType.DB)
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected DataPoint() {}

    public DataPoint(String dataPointCode, String name, String description, String category) {
        this.dataPointCode = dataPointCode;
        this.name = name;
        this.description = description;
        this.category = category;
    }

    public String getDataPointCode() { return dataPointCode; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getCategory() { return category; }
    public boolean isActive() { return active; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    @Override
    public String getId() {
        return dataPointCode;
    }
}
