package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.Clinic;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ClinicRepository extends JpaRepository<Clinic, UUID> {
    Optional<Clinic> findByCode(String code);
    List<Clinic> findByActiveTrueOrderByNameAsc();
}
