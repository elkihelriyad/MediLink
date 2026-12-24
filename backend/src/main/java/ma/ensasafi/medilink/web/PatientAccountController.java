package ma.ensasafi.medilink.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import ma.ensasafi.medilink.domain.repository.AuditLogRepository;
import ma.ensasafi.medilink.security.AuthenticatedUser;
import ma.ensasafi.medilink.service.IdentityAndPrivacyService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/patients/me")
public class PatientAccountController {

    private final IdentityAndPrivacyService identityService;
    private final AuditLogRepository auditLogRepository;

    public PatientAccountController(
            IdentityAndPrivacyService identityService,
            AuditLogRepository auditLogRepository) {
        this.identityService = identityService;
        this.auditLogRepository = auditLogRepository;
    }

    @GetMapping("/dependents")
    public List<Map<String, Object>> listDependents(@AuthenticationPrincipal AuthenticatedUser actor) {
        return identityService.listDependents(actor);
    }

    @PostMapping("/dependents")
    public ResponseEntity<Map<String, Object>> addDependent(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody IdentityAndPrivacyService.CreateDependentRequest req,
            HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(identityService.addDependent(actor, req, http.getRemoteAddr()));
    }

    @PatchMapping("/dependents/{id}/delegation")
    public Map<String, Object> toggleDelegation(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id,
            @RequestParam boolean active,
            HttpServletRequest http) {
        return identityService.toggleDelegation(actor, id, active, http.getRemoteAddr());
    }

    @PostMapping("/dependents/{id}/emancipate")
    public Map<String, Object> emancipate(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id,
            @Valid @RequestBody IdentityAndPrivacyService.EmancipateRequest req,
            HttpServletRequest http) {
        return identityService.emancipateDependentAt18(actor, id, req, http.getRemoteAddr());
    }

    @GetMapping("/consents")
    public List<Map<String, Object>> listConsents(@AuthenticationPrincipal AuthenticatedUser actor) {
        return identityService.listConsents(actor);
    }

    @PostMapping("/consents")
    public Map<String, Object> recordConsent(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody IdentityAndPrivacyService.UpdateConsentRequest req,
            HttpServletRequest http) {
        return identityService.recordConsent(actor, req, http.getRemoteAddr());
    }

    @PutMapping("/preferences")
    public Map<String, Object> updatePreferences(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody IdentityAndPrivacyService.UpdatePreferencesRequest req,
            HttpServletRequest http) {
        return identityService.updatePreferences(actor, req, http.getRemoteAddr());
    }

    @GetMapping("/audit-trail")
    public List<Map<String, Object>> myAuditTrail(@AuthenticationPrincipal AuthenticatedUser actor) {
        return auditLogRepository.findTop200ByPatientSubjectIdOrderByIdDesc(actor.userId())
                .stream()
                .map(a -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", a.getId());
                    m.put("actorEmail", a.getActorEmail());
                    m.put("actorRole", a.getActorRole());
                    m.put("action", a.getAction());
                    m.put("resourceType", a.getResourceType());
                    m.put("details", a.getDetails());
                    m.put("anomalyAlert", a.isAnomalyAlert());
                    m.put("entryHash", a.getEntryHash());
                    m.put("occurredAt", a.getOccurredAt());
                    return m;
                }).toList();
    }

    @GetMapping("/export")
    public Map<String, Object> exportArchive(
            @AuthenticationPrincipal AuthenticatedUser actor,
            HttpServletRequest http) {
        return identityService.exportStructuredArchive(actor, http.getRemoteAddr());
    }

    @PostMapping("/erasure")
    public Map<String, Object> eraseAccount(
            @AuthenticationPrincipal AuthenticatedUser actor,
            HttpServletRequest http) {
        return identityService.erasePersonalAccount(actor, http.getRemoteAddr());
    }
}
