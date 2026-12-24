package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.ConsultationNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ConsultationNoteRepository extends JpaRepository<ConsultationNote, UUID> {
    List<ConsultationNote> findByMedicalRecordIdOrderByCreatedAtDesc(UUID medicalRecordId);
}
