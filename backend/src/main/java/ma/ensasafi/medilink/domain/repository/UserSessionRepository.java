package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserSessionRepository extends JpaRepository<UserSession, UUID> {
    Optional<UserSession> findByRefreshTokenHashAndRevokedFalse(String refreshTokenHash);
    List<UserSession> findByUserIdOrderByLastActiveAtDesc(UUID userId);
    boolean existsByUserIdAndIpAddress(UUID userId, String ipAddress);
}
