package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.UserAccount;
import ma.ensasafi.medilink.domain.enums.SystemRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {
    Optional<UserAccount> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    List<UserAccount> findByPrimaryRoleOrderByLastNameAsc(SystemRole role);
}
