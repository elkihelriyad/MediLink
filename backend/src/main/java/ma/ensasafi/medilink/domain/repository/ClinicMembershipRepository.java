package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.ClinicMembership;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ClinicMembershipRepository extends JpaRepository<ClinicMembership, UUID> {
    List<ClinicMembership> findByUserIdAndActiveTrue(UUID userId);
    List<ClinicMembership> findByClinicIdAndActiveTrue(UUID clinicId);
    boolean existsByUserIdAndClinicIdAndActiveTrue(UUID userId, UUID clinicId);
}
