package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.PatientConsent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PatientConsentRepository extends JpaRepository<PatientConsent, UUID> {
    List<PatientConsent> findByPatientIdOrderByRecordedAtDesc(UUID patientId);
    List<PatientConsent> findByPatientIdAndConsentTypeAndGrantedTrue(UUID patientId, String consentType);
}
