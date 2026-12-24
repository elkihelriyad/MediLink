package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.MedicalAct;
import ma.ensasafi.medilink.domain.entity.ScheduleException;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface ScheduleExceptionRepository extends JpaRepository<ScheduleException, UUID> {
    List<ScheduleException> findByDoctorIdAndEndDatetimeAfterAndStartDatetimeBefore(
            UUID doctorId, LocalDateTime rangeStart, LocalDateTime rangeEnd);
}
