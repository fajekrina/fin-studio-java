package id.co.bni.finstudio.widget.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VersionDataPointRepository extends JpaRepository<VersionDataPoint, VersionDataPoint.Key> {

    @Query("select v.dataPointCode from VersionDataPoint v where v.versionId = :versionId")
    List<String> findCodesByVersionId(@Param("versionId") String versionId);
}
