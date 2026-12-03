package id.co.bni.finstudio.datapoint.domain;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HtmlReferenceRepository extends JpaRepository<HtmlReference, String> {

    List<HtmlReference> findByDataPointCodeAndActiveOrderByNameAsc(String dataPointCode, boolean active);

    List<HtmlReference> findByDataPointCodeInAndActiveOrderByNameAsc(Collection<String> codes, boolean active);
}
