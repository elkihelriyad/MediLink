package ma.ensasafi.medilink.service;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import ma.ensasafi.medilink.audit.AuditService;
import ma.ensasafi.medilink.common.ApiException;
import ma.ensasafi.medilink.domain.entity.*;
import ma.ensasafi.medilink.domain.enums.SystemRole;
import ma.ensasafi.medilink.domain.repository.*;
import ma.ensasafi.medilink.security.AuthenticatedUser;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.*;

@Service
public class IdentityAndPrivacyService {

    public record CreateDependentRequest(
            @NotBlank String firstName,
            @NotBlank String lastName,
            @NotNull LocalDate birthDate,
            String gender,
            @NotBlank String relationship,
            String delegatedToEmail,
            String allergies
    ) {}

    public record UpdateConsentRequest(
            @NotBlank String consentType,
            UUID targetClinicId,
            boolean granted,
            String maskedSections
    ) {}

    public record UpdatePreferencesRequest(
            String phone,
            boolean notifyEmail,
            boolean notifySms,
            boolean notifyWeb,
            String preferredLanguage
    ) {}

    public record EmancipateRequest(@NotBlank String adultEmail, @NotBlank String password, boolean consentAccepted) {}

    private final UserAccountRepository userRepository;
    private final DependentProfileRepository dependentRepository;
    private final PatientConsentRepository consentRepository;
    private final ClinicRepository clinicRepository;
    private final AppointmentRepository appointmentRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final PaymentTransactionRepository paymentRepository;
    private final AuditLogRepository auditLogRepository;
    private final UserSessionRepository sessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public IdentityAndPrivacyService(
            UserAccountRepository userRepository,
            DependentProfileRepository dependentRepository,
            PatientConsentRepository consentRepository,
            ClinicRepository clinicRepository,
            AppointmentRepository appointmentRepository,
            MedicalRecordRepository medicalRecordRepository,
            PrescriptionRepository prescriptionRepository,
            PaymentTransactionRepository paymentRepository,
            AuditLogRepository auditLogRepository,
            UserSessionRepository sessionRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService) {
        this.userRepository = userRepository;
        this.dependentRepository = dependentRepository;
        this.consentRepository = consentRepository;
        this.clinicRepository = clinicRepository;
        this.appointmentRepository = appointmentRepository;
        this.medicalRecordRepository = medicalRecordRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.paymentRepository = paymentRepository;
        this.auditLogRepository = auditLogRepository;
        this.sessionRepository = sessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listDependents(AuthenticatedUser actor) {
        List<DependentProfile> list = new ArrayList<>(dependentRepository.findByGuardianIdOrderByFirstNameAsc(actor.userId()));
        list.addAll(dependentRepository.findByDelegatedToEmailIgnoreCaseAndDelegationActiveTrue(actor.email()));
        return list.stream().map(this::toDependentDto).toList();
    }

    @Transactional
    public Map<String, Object> addDependent(AuthenticatedUser actor, CreateDependentRequest req, String ipAddress) {
        UserAccount guardian = userRepository.findById(actor.userId())
                .orElseThrow(() -> ApiException.notFound("Compte titulaire introuvable."));
        int age = Period.between(req.birthDate(), LocalDate.now()).getYears();
        if (age < 0 || age >= 18) {
            throw ApiException.badRequest("DEPENDENT_MUST_BE_MINOR",
                    "Conformément à la règle RG3, le rattachement de proche est réservé aux mineurs de moins de 18 ans.");
        }
        DependentProfile dep = new DependentProfile();
        dep.setGuardian(guardian);
        dep.setFirstName(req.firstName().trim());
        dep.setLastName(req.lastName().trim());
        dep.setBirthDate(req.birthDate());
        dep.setGender(req.gender());
        dep.setRelationship(req.relationship());
        dep.setDelegatedToEmail(req.delegatedToEmail() != null && !req.delegatedToEmail().isBlank()
                ? req.delegatedToEmail().trim().toLowerCase() : null);
        dep.setDelegationActive(true);
        dep.setAllergies(req.allergies());
        dependentRepository.save(dep);

        auditService.record(actor, null, actor.userId(), "DEPENDENT_ADDED",
                "DEPENDENT", dep.getId().toString(), ipAddress,
                "Rattachement mineur : " + dep.getFullName(), false);
        return toDependentDto(dep);
    }

    @Transactional
    public Map<String, Object> toggleDelegation(AuthenticatedUser actor, UUID dependentId, boolean active, String ipAddress) {
        DependentProfile dep = dependentRepository.findById(dependentId)
                .orElseThrow(() -> ApiException.notFound("Proche introuvable."));
        if (!dep.getGuardian().getId().equals(actor.userId())) {
            throw ApiException.forbidden("Seul le représentant légal principal peut modifier la délégation.");
        }
        dep.setDelegationActive(active);
        dependentRepository.save(dep);
        auditService.record(actor, null, actor.userId(), active ? "DELEGATION_ENABLED" : "DELEGATION_REVOKED",
                "DEPENDENT", dep.getId().toString(), ipAddress, "Mise à jour délégation proche", false);
        return toDependentDto(dep);
    }

    @Transactional
    public Map<String, Object> emancipateDependentAt18(AuthenticatedUser actor, UUID dependentId, EmancipateRequest req, String ipAddress) {
        DependentProfile dep = dependentRepository.findById(dependentId)
                .orElseThrow(() -> ApiException.notFound("Proche introuvable."));
        if (!dep.getGuardian().getId().equals(actor.userId())) {
            throw ApiException.forbidden("Opération réservée au représentant légal.");
        }
        if (!req.consentAccepted()) {
            throw ApiException.badRequest("CONSENT_REQUIRED", "Le consentement au transfert du dossier à la majorité est requis.");
        }
        int age = Period.between(dep.getBirthDate(), LocalDate.now()).getYears();
        if (age < 18) {
            throw ApiException.badRequest("NOT_YET_ADULT", "Le transfert vers un compte autonome nécessite d'avoir atteint 18 ans (RG3).");
        }
        if (userRepository.existsByEmailIgnoreCase(req.adultEmail().trim())) {
            throw ApiException.conflict("EMAIL_EXISTS", "Cette adresse e-mail est déjà utilisée.");
        }

        UserAccount adult = new UserAccount();
        adult.setEmail(req.adultEmail().trim().toLowerCase());
        adult.setPasswordHash(passwordEncoder.encode(req.password()));
        adult.setFirstName(dep.getFirstName());
        adult.setLastName(dep.getLastName());
        adult.setBirthDate(dep.getBirthDate());
        adult.setPrimaryRole(SystemRole.PATIENT);
        adult.setEmailVerified(true);
        userRepository.save(adult);

        MedicalRecord rec = new MedicalRecord();
        rec.setPatient(adult);
        rec.setAllergies(dep.getAllergies());
        medicalRecordRepository.save(rec);

        dep.setEmancipatedUser(adult);
        dep.setDelegationActive(false);
        dependentRepository.save(dep);

        auditService.record(actor, null, adult.getId(), "DEPENDENT_TRANSFERRED_AT_MAJORITY",
                "DEPENDENT", dep.getId().toString(), ipAddress,
                "Transfert du compte mineur à 18 ans vers " + adult.getEmail(), false);
        return Map.of("transferredUserId", adult.getId(), "email", adult.getEmail());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listConsents(AuthenticatedUser actor) {
        return consentRepository.findByPatientIdOrderByRecordedAtDesc(actor.userId())
                .stream()
                .map(c -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", c.getId());
                    m.put("consentType", c.getConsentType());
                    m.put("policyVersion", c.getPolicyVersion());
                    m.put("granted", c.isGranted());
                    m.put("targetClinicId", c.getTargetClinic() != null ? c.getTargetClinic().getId() : null);
                    m.put("targetClinicName", c.getTargetClinic() != null ? c.getTargetClinic().getName() : "Tous les établissements du réseau");
                    m.put("maskedSections", c.getMaskedSections());
                    m.put("recordedAt", c.getRecordedAt());
                    return m;
                }).toList();
    }

    @Transactional
    public Map<String, Object> recordConsent(AuthenticatedUser actor, UpdateConsentRequest req, String ipAddress) {
        UserAccount patient = userRepository.findById(actor.userId())
                .orElseThrow(() -> ApiException.notFound("Patient introuvable."));

        // Revoquer d'eventuels consentements precedents sur la meme cible
        List<PatientConsent> previous = consentRepository.findByPatientIdAndConsentTypeAndGrantedTrue(actor.userId(), req.consentType());
        for (PatientConsent old : previous) {
            UUID oldClinic = old.getTargetClinic() != null ? old.getTargetClinic().getId() : null;
            if (Objects.equals(oldClinic, req.targetClinicId())) {
                old.setGranted(false);
                consentRepository.save(old);
            }
        }

        PatientConsent c = new PatientConsent();
        c.setPatient(patient);
        c.setConsentType(req.consentType());
        c.setPolicyVersion("v1.0-0908");
        c.setGranted(req.granted());
        if (req.targetClinicId() != null) {
            Clinic clinic = clinicRepository.findById(req.targetClinicId())
                    .orElseThrow(() -> ApiException.notFound("Établissement cible introuvable."));
            c.setTargetClinic(clinic);
        }
        c.setMaskedSections(req.maskedSections());
        c.setIpAddress(ipAddress);
        consentRepository.save(c);

        auditService.record(actor, req.targetClinicId(), actor.userId(),
                req.granted() ? "CONSENT_GRANTED" : "CONSENT_REVOKED",
                "PATIENT_CONSENT", c.getId().toString(), ipAddress,
                "Consentement " + req.consentType() + " (rubriques masquées: " + req.maskedSections() + ")", false);

        return Map.of("id", c.getId(), "granted", c.isGranted(), "recordedAt", c.getRecordedAt());
    }

    @Transactional
    public Map<String, Object> updatePreferences(AuthenticatedUser actor, UpdatePreferencesRequest req, String ipAddress) {
        UserAccount user = userRepository.findById(actor.userId())
                .orElseThrow(() -> ApiException.notFound("Utilisateur introuvable."));
        if (req.phone() != null) user.setPhone(req.phone());
        user.setNotifyEmail(req.notifyEmail());
        user.setNotifySms(req.notifySms());
        user.setNotifyWeb(req.notifyWeb());
        if (req.preferredLanguage() != null && List.of("fr", "ar", "en").contains(req.preferredLanguage())) {
            user.setPreferredLanguage(req.preferredLanguage());
        }
        userRepository.save(user);
        auditService.record(actor, null, actor.userId(), "PREFERENCES_UPDATED",
                "USER", user.getId().toString(), ipAddress, "Mise à jour des canaux de notification", false);
        return Map.of("updated", true);
    }

    @Transactional
    public Map<String, Object> exportStructuredArchive(AuthenticatedUser actor, String ipAddress) {
        UserAccount user = userRepository.findById(actor.userId())
                .orElseThrow(() -> ApiException.notFound("Utilisateur introuvable."));

        Map<String, Object> archive = new LinkedHashMap<>();
        archive.put("exportedAt", Instant.now().toString());
        archive.put("legalFramework", "Loi marocaine 09-08 & RGPD — Portabilité des données personnelles");
        archive.put("identity", Map.of(
                "id", user.getId(),
                "email", user.getEmail(),
                "firstName", user.getFirstName(),
                "lastName", user.getLastName(),
                "phone", user.getPhone() != null ? user.getPhone() : "",
                "birthDate", user.getBirthDate() != null ? user.getBirthDate().toString() : ""
        ));
        archive.put("dependents", listDependents(actor));
        archive.put("consents", listConsents(actor));
        archive.put("appointmentsCount", appointmentRepository.findByPatientIdOrderByStartTimeDesc(user.getId()).size());
        medicalRecordRepository.findByPatientId(user.getId()).ifPresent(rec -> {
            Map<String, Object> ehr = new LinkedHashMap<>();
            ehr.put("bloodGroup", rec.getBloodGroup());
            ehr.put("allergies", rec.getAllergies());
            ehr.put("chronicConditions", rec.getChronicConditions());
            ehr.put("ongoingTreatments", rec.getOngoingTreatments());
            ehr.put("vaccines", rec.getVaccines());
            archive.put("medicalRecord", ehr);
        });
        archive.put("prescriptionsCount", prescriptionRepository.findByPatientIdOrderByCreatedAtDesc(user.getId()).size());
        archive.put("transactionsCount", paymentRepository.findByPatientIdOrderByCreatedAtDesc(user.getId()).size());
        archive.put("auditAccessTrail", auditLogRepository.findTop200ByPatientSubjectIdOrderByIdDesc(user.getId())
                .stream()
                .map(a -> Map.of(
                        "action", a.getAction(),
                        "actorRole", a.getActorRole() != null ? a.getActorRole() : "SYSTEM",
                        "occurredAt", a.getOccurredAt().toString()
                )).toList());

        auditService.record(actor, null, actor.userId(), "GDPR_DATA_EXPORTED",
                "USER", user.getId().toString(), ipAddress, "Export structuré des données personnelles", false);
        return archive;
    }

    @Transactional
    public Map<String, Object> erasePersonalAccount(AuthenticatedUser actor, String ipAddress) {
        UserAccount user = userRepository.findById(actor.userId())
                .orElseThrow(() -> ApiException.notFound("Utilisateur introuvable."));
        if (user.getPrimaryRole() != SystemRole.PATIENT) {
            throw ApiException.badRequest("ROLE_CANNOT_SELF_ERASE",
                    "Les comptes professionnels relèvent de l'administration de l'établissement.");
        }
        String anonymizedTag = "anonyme-" + user.getId().toString().substring(0, 8);
        user.setEmail(anonymizedTag + "@efface.medilink.local");
        user.setFirstName("Patient");
        user.setLastName("Anonymisé");
        user.setPhone(null);
        user.setCinOrIdentifier(null);
        user.setActive(false);
        user.setErasedAt(Instant.now());
        userRepository.save(user);

        for (UserSession s : sessionRepository.findByUserIdOrderByLastActiveAtDesc(user.getId())) {
            s.setRevoked(true);
            sessionRepository.save(s);
        }

        auditService.record(actor, null, user.getId(), "GDPR_ACCOUNT_ANONYMIZED",
                "USER", user.getId().toString(), ipAddress,
                "Exercice du droit à l'effacement (conservation légale anonymisée des pièces comptables)", false);
        return Map.of("erased", true, "erasedAt", user.getErasedAt());
    }

    private Map<String, Object> toDependentDto(DependentProfile d) {
        int age = Period.between(d.getBirthDate(), LocalDate.now()).getYears();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", d.getId());
        m.put("firstName", d.getFirstName());
        m.put("lastName", d.getLastName());
        m.put("birthDate", d.getBirthDate());
        m.put("gender", d.getGender());
        m.put("relationship", d.getRelationship());
        m.put("delegatedToEmail", d.getDelegatedToEmail());
        m.put("delegationActive", d.isDelegationActive());
        m.put("minor", age < 18);
        return m;
    }
}
