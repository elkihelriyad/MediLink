package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.DependentProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DependentProfileRepository extends JpaRepository<DependentProfile, UUID> {
    List<DependentProfile> findByGuardianIdOrderByFirstNameAsc(UUID guardianId);
    List<DependentProfile> findByDelegatedToEmailIgnoreCaseAndDelegationActiveTrue(String email);
}
