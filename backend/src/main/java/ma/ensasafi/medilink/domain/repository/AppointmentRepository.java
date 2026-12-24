package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.Appointment;
import ma.ensasafi.medilink.domain.enums.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID> {
    List<Appointment> findByPatientIdOrderByStartTimeDesc(UUID patientId);
    List<Appointment> findByDoctorIdAndStartTimeBetweenOrderByStartTimeAsc(UUID doctorId, LocalDateTime from, LocalDateTime to);
    List<Appointment> findByClinicIdAndStartTimeBetweenOrderByStartTimeAsc(UUID clinicId, LocalDateTime from, LocalDateTime to);
    List<Appointment> findByStartTimeBetweenOrderByStartTimeAsc(LocalDateTime from, LocalDateTime to);
    List<Appointment> findByStatusAndLockExpiresAtBefore(AppointmentStatus status, Instant cutoff);
    Optional<Appointment> findByAttendanceConfirmToken(String token);

    @Query("""
        SELECT COUNT(a) > 0 FROM Appointment a
        WHERE a.doctor.id = :doctorId
          AND a.patient.id = :patientId
          AND a.status IN ('CONFIRMED', 'IN_PROGRESS', 'COMPLETED')
        """)
    boolean existsCareRelationship(@Param("doctorId") UUID doctorId, @Param("patientId") UUID patientId);

    @Query("""
        SELECT a FROM Appointment a
        WHERE a.doctor.id = :doctorId
          AND a.status IN ('LOCKED', 'CONFIRMED', 'IN_PROGRESS')
          AND a.startTime < :endTime
          AND a.endTime > :startTime
          AND (:excludeId IS NULL OR a.id <> :excludeId)
        """)
    List<Appointment> findOverlappingActiveAppointments(
            @Param("doctorId") UUID doctorId,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime,
            @Param("excludeId") UUID excludeId);
}
