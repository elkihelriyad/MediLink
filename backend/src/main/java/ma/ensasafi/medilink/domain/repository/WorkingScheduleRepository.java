package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.MedicalAct;
import ma.ensasafi.medilink.domain.entity.ScheduleException;
import ma.ensasafi.medilink.domain.entity.WorkingSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface WorkingScheduleRepository extends JpaRepository<WorkingSchedule, UUID> {
    List<WorkingSchedule> findByDoctorIdAndActiveTrueOrderByDayOfWeekAscStartTimeAsc(UUID doctorId);
    List<WorkingSchedule> findByClinicIdAndActiveTrueOrderByDayOfWeekAscStartTimeAsc(UUID clinicId);
    List<WorkingSchedule> findByDoctorIdAndDayOfWeekAndActiveTrue(UUID doctorId, int dayOfWeek);
}
