package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    Optional<AuditLog> findTopByOrderByIdDesc();
    List<AuditLog> findAllByOrderByIdAsc();
    List<AuditLog> findTop200ByOrderByIdDesc();
    List<AuditLog> findTop200ByClinicIdOrderByIdDesc(UUID clinicId);
    List<AuditLog> findTop200ByPatientSubjectIdOrderByIdDesc(UUID patientSubjectId);
    List<AuditLog> findTop100ByAnomalyAlertTrueOrderByIdDesc();
}
