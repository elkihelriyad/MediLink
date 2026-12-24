package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.DoctorProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DoctorProfileRepository extends JpaRepository<DoctorProfile, UUID> {
    Optional<DoctorProfile> findByUserId(UUID userId);
    List<DoctorProfile> findBySpecialtyCodeIgnoreCase(String specialtyCode);
}
