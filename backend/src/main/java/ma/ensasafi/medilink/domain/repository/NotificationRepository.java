package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.Notification;
import ma.ensasafi.medilink.domain.entity.NotificationTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    List<Notification> findByRecipientIdOrderByCreatedAtDesc(UUID recipientId);
    long countByRecipientIdAndReadAtIsNull(UUID recipientId);
    Optional<Notification> findByIdempotencyKey(String idempotencyKey);
}
