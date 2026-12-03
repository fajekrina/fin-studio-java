package id.co.bni.finstudio.widget.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WidgetRepository extends JpaRepository<Widget, String> {

    /** Setara WidgetRepository.find_by_id Python: widget berstatus deleted dianggap tidak ada. */
    @Query("select w from Widget w where w.widgetId = :widgetId and w.status <> 'deleted'")
    Optional<Widget> findActiveById(@Param("widgetId") String widgetId);

    @Query("""
            select w from Widget w
            where w.userId = :userId and w.status <> 'deleted'
              and (:status is null or w.status = :status)
            order by w.updatedAt desc
            """)
    List<Widget> findByUser(@Param("userId") String userId, @Param("status") String status, Pageable pageable);

    @Query("""
            select count(w.widgetId) from Widget w
            where w.userId = :userId and w.status <> 'deleted'
              and (:status is null or w.status = :status)
            """)
    long countByUser(@Param("userId") String userId, @Param("status") String status);
}
