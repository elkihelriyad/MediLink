package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.MedicalAct;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MedicalActRepository extends JpaRepository<MedicalAct, UUID> {
    List<MedicalAct> findByClinicIdAndActiveTrueOrderByLabelAsc(UUID clinicId);
}
