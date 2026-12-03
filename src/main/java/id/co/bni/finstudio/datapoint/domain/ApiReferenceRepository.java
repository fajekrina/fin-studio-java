package id.co.bni.finstudio.datapoint.domain;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApiReferenceRepository extends JpaRepository<ApiReference, String> {

    List<ApiReference> findByDataPointCodeAndActiveOrderByNameAsc(String dataPointCode, boolean active);

    List<ApiReference> findByDataPointCodeInAndActiveOrderByNameAsc(Collection<String> codes, boolean active);
}
