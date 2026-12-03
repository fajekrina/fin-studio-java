package id.co.bni.finstudio.datapoint.domain;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DataPointRepository extends JpaRepository<DataPoint, String> {

    List<DataPoint> findByActiveOrderByNameAsc(boolean active);

    List<DataPoint> findByActiveAndCategoryOrderByNameAsc(boolean active, String category);

    List<DataPoint> findByDataPointCodeIn(Collection<String> codes);
}
