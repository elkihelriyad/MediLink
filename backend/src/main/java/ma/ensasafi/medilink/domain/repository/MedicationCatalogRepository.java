package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.MedicationCatalogItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MedicationCatalogRepository extends JpaRepository<MedicationCatalogItem, UUID> {
    List<MedicationCatalogItem> findByNameContainingIgnoreCaseOrActiveSubstanceContainingIgnoreCaseOrderByNameAsc(
            String nameQuery, String substanceQuery);
}
