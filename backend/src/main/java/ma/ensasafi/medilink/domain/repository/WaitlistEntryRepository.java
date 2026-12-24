package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.WaitlistEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface WaitlistEntryRepository extends JpaRepository<WaitlistEntry, UUID> {
    List<WaitlistEntry> findByDoctorIdAndPreferredDateAndStatusOrderByPriorityScoreDescCreatedAtAsc(
            UUID doctorId, LocalDate preferredDate, String status);
    List<WaitlistEntry> findByPatientIdOrderByCreatedAtDesc(UUID patientId);
    List<WaitlistEntry> findByClinicIdOrderByCreatedAtDesc(UUID clinicId);
    List<WaitlistEntry> findByStatusAndOfferExpiresAtBefore(String status, Instant cutoff);
}
