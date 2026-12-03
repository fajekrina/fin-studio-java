package id.co.bni.finstudio.widget.domain;

import id.co.bni.finstudio.common.persistence.AssignedIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.Objects;

/** Tabel {@code version_data_points}: @mention yang dipakai sebuah versi. */
@Entity
@Table(name = "version_data_points")
@IdClass(VersionDataPoint.Key.class)
public class VersionDataPoint extends AssignedIdEntity<VersionDataPoint.Key> {

    @Id
    @Column(name = "version_id", length = 26)
    private String versionId;

    @Id
    @Column(name = "data_point_code", length = 100)
    private String dataPointCode;

    protected VersionDataPoint() {}

    public VersionDataPoint(String versionId, String dataPointCode) {
        this.versionId = versionId;
        this.dataPointCode = dataPointCode;
    }

    public String getVersionId() { return versionId; }
    public String getDataPointCode() { return dataPointCode; }

    @Override
    public Key getId() {
        return new Key(versionId, dataPointCode);
    }

    public static class Key implements Serializable {
        private String versionId;
        private String dataPointCode;

        public Key() {}

        public Key(String versionId, String dataPointCode) {
            this.versionId = versionId;
            this.dataPointCode = dataPointCode;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key other
                    && Objects.equals(versionId, other.versionId)
                    && Objects.equals(dataPointCode, other.dataPointCode);
        }

        @Override
        public int hashCode() {
            return Objects.hash(versionId, dataPointCode);
        }
    }
}
