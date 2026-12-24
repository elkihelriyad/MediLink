package ma.ensasafi.medilink.audit;

import ma.ensasafi.medilink.common.CryptoService;
import ma.ensasafi.medilink.domain.entity.AuditLog;
import ma.ensasafi.medilink.domain.repository.AuditLogRepository;
import ma.ensasafi.medilink.security.AuthenticatedUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AuditService {

    private static final String GENESIS_HASH = "0000000000000000000000000000000000000000000000000000000000000000";
    private static final long AUDIT_CHAIN_ADVISORY_LOCK_KEY = 9_104_822_026L;

    private final AuditLogRepository auditLogRepository;
    private final JdbcTemplate jdbcTemplate;

    public AuditService(AuditLogRepository auditLogRepository, JdbcTemplate jdbcTemplate) {
        this.auditLogRepository = auditLogRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog record(AuthenticatedUser actor,
                           UUID clinicId,
                           UUID patientSubjectId,
                           String action,
                           String resourceType,
                           String resourceId,
                           String ipAddress,
                           String details,
                           boolean anomalyAlert) {
        return appendAuditEntry(actor, clinicId, patientSubjectId, action, resourceType, resourceId, ipAddress, details, anomalyAlert);
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public AuditLog recordWithinCurrentTx(AuthenticatedUser actor,
                                          UUID clinicId,
                                          UUID patientSubjectId,
                                          String action,
                                          String resourceType,
                                          String resourceId,
                                          String ipAddress,
                                          String details,
                                          boolean anomalyAlert) {
        return appendAuditEntry(actor, clinicId, patientSubjectId, action, resourceType, resourceId, ipAddress, details, anomalyAlert);
    }

    private AuditLog appendAuditEntry(AuthenticatedUser actor,
                                      UUID clinicId,
                                      UUID patientSubjectId,
                                      String action,
                                      String resourceType,
                                      String resourceId,
                                      String ipAddress,
                                      String details,
                                      boolean anomalyAlert) {
        // Verrou transactionnel PostgreSQL garantissant une chaine SHA-256 strictement lineaire meme sous appels HTTP concurrents
        jdbcTemplate.queryForObject("SELECT pg_advisory_xact_lock(?)", Object.class, AUDIT_CHAIN_ADVISORY_LOCK_KEY);

        String prevHash = auditLogRepository.findTopByOrderByIdDesc()
                .map(AuditLog::getEntryHash)
                .orElse(GENESIS_HASH);

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        AuditLog log = new AuditLog();
        if (actor != null) {
            log.setActorUserId(actor.userId());
            log.setActorEmail(actor.email());
            log.setActorRole(actor.primaryRole().name());
        }
        log.setClinicId(clinicId);
        log.setPatientSubjectId(patientSubjectId);
        log.setAction(action);
        log.setResourceType(resourceType);
        log.setResourceId(resourceId);
        log.setIpAddress(ipAddress);
        log.setDetails(details);
        log.setAnomalyAlert(anomalyAlert);
        log.setOccurredAt(now);
        log.setPreviousHash(prevHash);
        log.setEntryHash(computeHash(log));
        return auditLogRepository.saveAndFlush(log);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> verifyChainIntegrity() {
        List<AuditLog> all = auditLogRepository.findAllByOrderByIdAsc();
        String expectedPrev = GENESIS_HASH;
        for (AuditLog entry : all) {
            if (!expectedPrev.equals(entry.getPreviousHash())) {
                return Map.of(
                        "valid", false,
                        "checkedEntries", all.size(),
                        "corruptedEntryId", entry.getId(),
                        "reason", "Rupture du chaînage previous_hash détectée"
                );
            }
            String recomputed = computeHash(entry);
            if (!recomputed.equals(entry.getEntryHash())) {
                return Map.of(
                        "valid", false,
                        "checkedEntries", all.size(),
                        "corruptedEntryId", entry.getId(),
                        "reason", "Empreinte SHA-256 altérée sur l'entrée #" + entry.getId()
                );
            }
            expectedPrev = entry.getEntryHash();
        }
        return Map.of(
                "valid", true,
                "checkedEntries", all.size(),
                "headHash", expectedPrev
        );
    }

    public static String computeHash(AuditLog log) {
        Instant truncated = log.getOccurredAt().truncatedTo(ChronoUnit.MICROS);
        String payload = String.join("|",
                log.getPreviousHash(),
                String.valueOf(log.getActorUserId()),
                String.valueOf(log.getActorRole()),
                String.valueOf(log.getClinicId()),
                String.valueOf(log.getPatientSubjectId()),
                log.getAction(),
                log.getResourceType(),
                String.valueOf(log.getResourceId()),
                String.valueOf(log.getDetails()),
                String.valueOf(log.isAnomalyAlert()),
                String.valueOf(truncated.toEpochMilli())
        );
        return CryptoService.sha256Hex(payload);
    }
}
