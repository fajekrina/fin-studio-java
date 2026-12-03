package id.co.bni.finstudio.carding.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CardingVersionRepository extends JpaRepository<CardingVersion, String> {

    /** List, bukan Optional: Python memakai scalar_one_or_none yang gagal jika ada lebih dari satu baris. */
    List<CardingVersion> findByWidgetIdAndActiveTrue(String widgetId);

    List<CardingVersion> findByWidgetIdAndVersionNumber(String widgetId, int versionNumber);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update CardingVersion c set c.active = false where c.widgetId = :widgetId")
    int deactivateAllForWidget(@Param("widgetId") String widgetId);
}
