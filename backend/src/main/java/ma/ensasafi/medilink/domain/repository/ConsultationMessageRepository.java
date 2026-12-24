package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.ConsultationMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ConsultationMessageRepository extends JpaRepository<ConsultationMessage, UUID> {
    List<ConsultationMessage> findBySessionIdOrderBySentAtAsc(UUID sessionId);
}
