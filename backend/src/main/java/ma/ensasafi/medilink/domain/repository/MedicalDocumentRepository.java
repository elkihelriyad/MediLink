package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.MedicalDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MedicalDocumentRepository extends JpaRepository<MedicalDocument, UUID> {
    List<MedicalDocument> findByPatientIdOrderByCreatedAtDesc(UUID patientId);
}
