package ma.ensasafi.medilink.security;

import ma.ensasafi.medilink.audit.AuditService;
import ma.ensasafi.medilink.common.ApiException;
import ma.ensasafi.medilink.domain.entity.*;
import ma.ensasafi.medilink.domain.enums.SystemRole;
import ma.ensasafi.medilink.domain.repository.*;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;

@Component
public class ClinicalAccessEvaluator {

    public record AccessDecision(
            boolean allowed,
            Set<String> maskedSections,
            boolean emergencyGrantUsed,
            UUID activeClinicId
    ) {}

    private final DoctorProfileRepository doctorProfileRepository;
    private final AppointmentRepository appointmentRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final PatientConsentRepository patientConsentRepository;
    private final EmergencyAccessGrantRepository emergencyAccessGrantRepository;
    private final DependentProfileRepository dependentProfileRepository;
    private final AuditService auditService;

    public ClinicalAccessEvaluator(
            DoctorProfileRepository doctorProfileRepository,
            AppointmentRepository appointmentRepository,
            MedicalRecordRepository medicalRecordRepository,
            PatientConsentRepository patientConsentRepository,
            EmergencyAccessGrantRepository emergencyAccessGrantRepository,
            DependentProfileRepository dependentProfileRepository,
            AuditService auditService) {
        this.doctorProfileRepository = doctorProfileRepository;
        this.appointmentRepository = appointmentRepository;
        this.medicalRecordRepository = medicalRecordRepository;
        this.patientConsentRepository = patientConsentRepository;
        this.emergencyAccessGrantRepository = emergencyAccessGrantRepository;
        this.dependentProfileRepository = dependentProfileRepository;
        this.auditService = auditService;
    }

    public AccessDecision assertCanReadMedicalRecord(AuthenticatedUser actor, UUID patientUserId, String ipAddress) {
        if (actor == null) {
            throw ApiException.unauthorized("Authentification requise.");
        }
        // RG2 : Secretaire et administrateurs n'ont JAMAIS acces au contenu medical
        if (actor.primaryRole() == SystemRole.SECRETARY
                || actor.primaryRole() == SystemRole.CLINIC_ADMIN
                || actor.primaryRole() == SystemRole.SUPER_ADMIN) {
            auditService.record(actor, null, patientUserId, "FORBIDDEN_CLINICAL_ACCESS_ATTEMPT",
                    "MEDICAL_RECORD", patientUserId.toString(), ipAddress,
                    "Tentative d'accès clinique bloquée pour le rôle " + actor.primaryRole(), true);
            throw ApiException.forbidden("Accès strictement interdit : votre rôle administratif ne permet aucune lecture médicale.");
        }

        if (actor.primaryRole() == SystemRole.PATIENT) {
            if (actor.userId().equals(patientUserId)) {
                return new AccessDecision(true, Set.of(), false, null);
            }
            boolean isGuardian = dependentProfileRepository.findByGuardianIdOrderByFirstNameAsc(actor.userId())
                    .stream()
                    .anyMatch(d -> d.getEmancipatedUser() == null && d.isDelegationActive());
            if (!isGuardian) {
                auditService.record(actor, null, patientUserId, "UNAUTHORIZED_PATIENT_RECORD_READ",
                        "MEDICAL_RECORD", patientUserId.toString(), ipAddress, "Patient non autorisé", true);
                throw ApiException.forbidden("Vous ne pouvez consulter que votre propre dossier médical ou celui de vos proches rattachés.");
            }
            return new AccessDecision(true, Set.of(), false, null);
        }

        // Role DOCTOR : verifier relation de soin dans la meme clinique, consentement inter-cliniques (D2) ou bris de glace (D7)
        DoctorProfile doctor = doctorProfileRepository.findByUserId(actor.userId())
                .orElseThrow(() -> ApiException.forbidden("Profil praticien introuvable."));

        MedicalRecord record = medicalRecordRepository.findByPatientId(patientUserId).orElse(null);
        UUID originClinicId = (record != null && record.getOriginClinic() != null)
                ? record.getOriginClinic().getId() : null;

        boolean directCareRelationship = appointmentRepository.existsCareRelationship(doctor.getId(), patientUserId);
        boolean sameClinicAsOrigin = originClinicId == null || actor.hasAccessToClinic(originClinicId);

        if (directCareRelationship && sameClinicAsOrigin) {
            return new AccessDecision(true, Set.of(), false, originClinicId);
        }

        // Verification consentement de partage inter-etablissements (D2, REC2)
        List<PatientConsent> consents = patientConsentRepository
                .findByPatientIdAndConsentTypeAndGrantedTrue(patientUserId, "CROSS_CLINIC_SHARING");
        for (PatientConsent consent : consents) {
            boolean clinicMatches = consent.getTargetClinic() == null
                    || actor.hasAccessToClinic(consent.getTargetClinic().getId());
            if (clinicMatches) {
                Set<String> masked = parseMaskedSections(consent.getMaskedSections());
                return new AccessDecision(true, masked, false,
                        consent.getTargetClinic() != null ? consent.getTargetClinic().getId() : originClinicId);
            }
        }

        // Verification acces d'urgence « bris de glace » actif (D7, RG6)
        Optional<EmergencyAccessGrant> emergency = emergencyAccessGrantRepository
                .findFirstByPatientIdAndDoctorUserIdAndExpiresAtAfterOrderByGrantedAtDesc(
                        patientUserId, actor.userId(), Instant.now());
        if (emergency.isPresent()) {
            EmergencyAccessGrant grant = emergency.get();
            auditService.record(actor, grant.getClinic().getId(), patientUserId, "EMERGENCY_BREAK_GLASS_READ",
                    "MEDICAL_RECORD", patientUserId.toString(), ipAddress,
                    "Consultation sous accès d'urgence : " + grant.getJustification(), true);
            return new AccessDecision(true, Set.of(), true, grant.getClinic().getId());
        }

        // RG6 & REC2 : Hors relation de soin et sans consentement -> blocage + alerte d'audit
        auditService.record(actor, null, patientUserId, "BLOCKED_CROSS_CLINIC_READ",
                "MEDICAL_RECORD", patientUserId.toString(), ipAddress,
                "Lecture inter-établissements refusée faute de relation de soin ou de consentement patient.", true);
        throw ApiException.forbidden(
                "Dossier relevant d'un autre établissement sans consentement de partage actif. En cas d'urgence vitale, déclenchez un accès « bris de glace » justifié.");
    }

    private Set<String> parseMaskedSections(String csv) {
        if (csv == null || csv.isBlank()) return Set.of();
        Set<String> out = new HashSet<>();
        for (String part : csv.split(",")) {
            String trimmed = part.trim().toUpperCase();
            if (!trimmed.isEmpty()) out.add(trimmed);
        }
        return out;
    }
}
