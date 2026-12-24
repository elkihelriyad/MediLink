package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.NotificationTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationTemplateRepository extends JpaRepository<NotificationTemplate, UUID> {
    List<NotificationTemplate> findByClinicIdOrClinicIsNullOrderByTemplateCodeAscLanguageAsc(UUID clinicId);
    Optional<NotificationTemplate> findFirstByClinicIdAndTemplateCodeAndChannelAndLanguage(
            UUID clinicId, String templateCode, String channel, String language);
    Optional<NotificationTemplate> findFirstByClinicIsNullAndTemplateCodeAndChannelAndLanguage(
            String templateCode, String channel, String language);
}
