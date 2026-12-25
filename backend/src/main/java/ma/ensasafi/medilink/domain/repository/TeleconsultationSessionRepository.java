package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.TeleconsultationSession;
import ma.ensasafi.medilink.domain.enums.TeleconsultationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TeleconsultationSessionRepository extends JpaRepository<TeleconsultationSession, UUID> {
    Optional<TeleconsultationSession> findByAppointmentId(UUID appointmentId);
    Optional<TeleconsultationSession> findByRoomCode(String roomCode);
    List<TeleconsultationSession> findByAppointmentDoctorIdAndStatus(UUID doctorId, TeleconsultationStatus status);
    List<TeleconsultationSession> findByStatus(TeleconsultationStatus status);
}
