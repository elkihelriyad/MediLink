package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.EmergencyAccessGrant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmergencyAccessGrantRepository extends JpaRepository<EmergencyAccessGrant, UUID> {
    Optional<EmergencyAccessGrant> findFirstByPatientIdAndDoctorUserIdAndExpiresAtAfterOrderByGrantedAtDesc(
            UUID patientId, UUID doctorUserId, Instant now);
    List<EmergencyAccessGrant> findByClinicIdOrderByGrantedAtDesc(UUID clinicId);
    List<EmergencyAccessGrant> findAllByOrderByGrantedAtDesc();
}
