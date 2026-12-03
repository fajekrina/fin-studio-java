package id.co.bni.finstudio.widget.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WidgetVersionRepository extends JpaRepository<WidgetVersion, String> {

    List<WidgetVersion> findByWidgetIdAndVersionNumber(String widgetId, int versionNumber);

    Optional<WidgetVersion> findTopByWidgetIdOrderByVersionNumberDesc(String widgetId);

    List<WidgetVersion> findByWidgetIdOrderByVersionNumberDesc(String widgetId);
}
