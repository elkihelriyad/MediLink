package ma.ensasafi.medilink.service;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ma.ensasafi.medilink.audit.AuditService;
import ma.ensasafi.medilink.common.ApiException;
import ma.ensasafi.medilink.common.CryptoService;
import ma.ensasafi.medilink.domain.entity.*;
import ma.ensasafi.medilink.domain.enums.PrescriptionStatus;
import ma.ensasafi.medilink.domain.enums.SystemRole;
import ma.ensasafi.medilink.domain.repository.*;
import ma.ensasafi.medilink.security.AuthenticatedUser;
import ma.ensasafi.medilink.security.ClinicalAccessEvaluator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class EhrAndPrescriptionService {

    public record UpdateMedicalRecordRequest(
            UUID originClinicId,
            String bloodGroup,
            String allergies,
            String chronicConditions,
            String surgicalHistory,
            String familyHistory,
            String ongoingTreatments,
            String vaccines,
            String lastVitalsJson
    ) {}

    public record AddConsultationNoteRequest(
            UUID appointmentId,
            @NotNull UUID clinicId,
            @NotBlank String chiefComplaint,
            @NotBlank String clinicalObservations,
            String diagnosis,
            String treatmentPlan,
            String vitalsJson
    ) {}

    public record BreakGlassRequest(
            @NotNull UUID clinicId,
            @NotBlank @Size(min = 15, max = 500) String justification
    ) {}

    public record PrescriptionLineInput(
            @NotBlank String medicationName,
            String activeSubstance,
            @NotBlank String dosage,
            @NotBlank String posology,
            String administrationRoute,
            @Min(1) int durationDays,
            String specificInstructions
    ) {}

    public record SavePrescriptionRequest(
            @NotNull UUID patientUserId,
            UUID dependentId,
            @NotNull UUID clinicId,
            UUID appointmentId,
            String generalInstructions,
            String allergyOverrideReason,
            @NotEmpty List<PrescriptionLineInput> lines,
            boolean signImmediately
    ) {}

    private static final String MASKED_PLACEHOLDER = "[Rubrique masquée par le consentement du patient]";

    private final MedicalRecordRepository medicalRecordRepository;
    private final ConsultationNoteRepository noteRepository;
    private final EmergencyAccessGrantRepository emergencyRepository;
    private final MedicalDocumentRepository documentRepository;
    private final MedicationCatalogRepository catalogRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final UserAccountRepository userRepository;
    private final DependentProfileRepository dependentRepository;
    private final DoctorProfileRepository doctorRepository;
    private final ClinicRepository clinicRepository;
    private final ClinicMembershipRepository membershipRepository;
    private final AppointmentRepository appointmentRepository;
    private final NotificationRepository notificationRepository;
    private final ClinicalAccessEvaluator accessEvaluator;
    private final PdfGeneratorService pdfGeneratorService;
    private final AuditService auditService;
    private final int emergencyAccessHours;
    private final Path storageRoot;

    public EhrAndPrescriptionService(
            MedicalRecordRepository medicalRecordRepository,
            ConsultationNoteRepository noteRepository,
            EmergencyAccessGrantRepository emergencyRepository,
            MedicalDocumentRepository documentRepository,
            MedicationCatalogRepository catalogRepository,
            PrescriptionRepository prescriptionRepository,
            UserAccountRepository userRepository,
            DependentProfileRepository dependentRepository,
            DoctorProfileRepository doctorRepository,
            ClinicRepository clinicRepository,
            ClinicMembershipRepository membershipRepository,
            AppointmentRepository appointmentRepository,
            NotificationRepository notificationRepository,
            ClinicalAccessEvaluator accessEvaluator,
            PdfGeneratorService pdfGeneratorService,
            AuditService auditService,
            @Value("${medilink.ehr.emergency-access-hours:4}") int emergencyAccessHours,
            @Value("${medilink.ehr.storage-dir:./storage/medical-documents}") String storageDir) {
        this.medicalRecordRepository = medicalRecordRepository;
        this.noteRepository = noteRepository;
        this.emergencyRepository = emergencyRepository;
        this.documentRepository = documentRepository;
        this.catalogRepository = catalogRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.userRepository = userRepository;
        this.dependentRepository = dependentRepository;
        this.doctorRepository = doctorRepository;
        this.clinicRepository = clinicRepository;
        this.membershipRepository = membershipRepository;
        this.appointmentRepository = appointmentRepository;
        this.notificationRepository = notificationRepository;
        this.accessEvaluator = accessEvaluator;
        this.pdfGeneratorService = pdfGeneratorService;
        this.auditService = auditService;
        this.emergencyAccessHours = emergencyAccessHours;
        this.storageRoot = Paths.get(storageDir).toAbsolutePath().normalize();
    }

    @Transactional
    public Map<String, Object> getMedicalRecord(AuthenticatedUser actor, UUID patientUserId, String ipAddress) {
        ClinicalAccessEvaluator.AccessDecision decision =
                accessEvaluator.assertCanReadMedicalRecord(actor, patientUserId, ipAddress);

        UserAccount patient = userRepository.findById(patientUserId)
                .orElseThrow(() -> ApiException.notFound("Patient introuvable."));

        MedicalRecord record = medicalRecordRepository.findByPatientId(patientUserId)
                .orElseGet(() -> {
                    MedicalRecord created = new MedicalRecord();
                    created.setPatient(patient);
                    return medicalRecordRepository.save(created);
                });

        auditService.record(actor, decision.activeClinicId(), patientUserId,
                "MEDICAL_RECORD_VIEWED", "MEDICAL_RECORD", record.getId().toString(), ipAddress,
                decision.emergencyGrantUsed() ? "Lecture dossier sous bris de glace" : "Lecture autorisée du dossier médical",
                decision.emergencyGrantUsed());

        Set<String> masked = decision.maskedSections();
        List<ConsultationNote> notes = noteRepository.findByMedicalRecordIdOrderByCreatedAtDesc(record.getId());
        List<MedicalDocument> docs = documentRepository.findByPatientIdOrderByCreatedAtDesc(patientUserId);

        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", record.getId());
        dto.put("patientUserId", patient.getId());
        dto.put("patientName", patient.getFullName());
        dto.put("birthDate", patient.getBirthDate());
        dto.put("bloodGroup", record.getBloodGroup());
        // Les allergies vitales ne sont jamais masquees pour la securite therapeutique
        dto.put("allergies", record.getAllergies());
        dto.put("chronicConditions", masked.contains("CHRONIC_CONDITIONS") ? MASKED_PLACEHOLDER : record.getChronicConditions());
        dto.put("surgicalHistory", masked.contains("SURGICAL_HISTORY") ? MASKED_PLACEHOLDER : record.getSurgicalHistory());
        dto.put("familyHistory", masked.contains("FAMILY_HISTORY") ? MASKED_PLACEHOLDER : record.getFamilyHistory());
        dto.put("ongoingTreatments", masked.contains("ONGOING_TREATMENTS") ? MASKED_PLACEHOLDER : record.getOngoingTreatments());
        dto.put("vaccines", masked.contains("VACCINES") ? MASKED_PLACEHOLDER : record.getVaccines());
        dto.put("lastVitalsJson", record.getLastVitalsJson());
        dto.put("maskedSectionsApplied", masked);
        dto.put("emergencyAccessActive", decision.emergencyGrantUsed());
        dto.put("updatedAt", record.getUpdatedAt());
        dto.put("notes", masked.contains("CONSULTATION_NOTES") ? List.of()
                : notes.stream().map(this::toNoteDto).toList());
        dto.put("documents", masked.contains("DOCUMENTS") ? List.of()
                : docs.stream().map(this::toDocumentDto).toList());
        return dto;
    }

    @Transactional
    public Map<String, Object> updateMedicalRecordSummary(
            AuthenticatedUser actor, UUID patientUserId, UpdateMedicalRecordRequest req, String ipAddress) {
        if (actor.primaryRole() != SystemRole.DOCTOR) {
            throw ApiException.forbidden("Seul un médecin habilité peut mettre à jour la synthèse clinique.");
        }
        ClinicalAccessEvaluator.AccessDecision decision =
                accessEvaluator.assertCanReadMedicalRecord(actor, patientUserId, ipAddress);

        UserAccount patient = userRepository.findById(patientUserId)
                .orElseThrow(() -> ApiException.notFound("Patient introuvable."));

        MedicalRecord record = medicalRecordRepository.findByPatientId(patientUserId)
                .orElseGet(() -> {
                    MedicalRecord r = new MedicalRecord();
                    r.setPatient(patient);
                    return r;
                });

        if (record.getOriginClinic() == null && req.originClinicId() != null) {
            clinicRepository.findById(req.originClinicId()).ifPresent(record::setOriginClinic);
        }
        if (req.bloodGroup() != null) record.setBloodGroup(req.bloodGroup());
        if (req.allergies() != null) record.setAllergies(req.allergies());
        if (req.chronicConditions() != null) record.setChronicConditions(req.chronicConditions());
        if (req.surgicalHistory() != null) record.setSurgicalHistory(req.surgicalHistory());
        if (req.familyHistory() != null) record.setFamilyHistory(req.familyHistory());
        if (req.ongoingTreatments() != null) record.setOngoingTreatments(req.ongoingTreatments());
        if (req.vaccines() != null) record.setVaccines(req.vaccines());
        if (req.lastVitalsJson() != null) record.setLastVitalsJson(req.lastVitalsJson());
        record.setUpdatedAt(Instant.now());
        medicalRecordRepository.save(record);

        auditService.record(actor, decision.activeClinicId(), patientUserId,
                "MEDICAL_RECORD_UPDATED", "MEDICAL_RECORD", record.getId().toString(), ipAddress,
                "Mise à jour des antécédents/allergies/constantes (AES-256-GCM)", false);

        return getMedicalRecord(actor, patientUserId, ipAddress);
    }

    @Transactional
    public Map<String, Object> addConsultationNote(
            AuthenticatedUser actor, UUID patientUserId, AddConsultationNoteRequest req, String ipAddress) {
        if (actor.primaryRole() != SystemRole.DOCTOR) {
            throw ApiException.forbidden("Seul un médecin peut rédiger une note de consultation.");
        }
        accessEvaluator.assertCanReadMedicalRecord(actor, patientUserId, ipAddress);
        DoctorProfile doctor = doctorRepository.findByUserId(actor.userId())
                .orElseThrow(() -> ApiException.forbidden("Profil médecin introuvable."));
        Clinic clinic = clinicRepository.findById(req.clinicId())
                .orElseThrow(() -> ApiException.notFound("Établissement introuvable."));

        UserAccount patient = userRepository.findById(patientUserId)
                .orElseThrow(() -> ApiException.notFound("Patient introuvable."));
        MedicalRecord record = medicalRecordRepository.findByPatientId(patientUserId)
                .orElseGet(() -> {
                    MedicalRecord r = new MedicalRecord();
                    r.setPatient(patient);
                    r.setOriginClinic(clinic);
                    return medicalRecordRepository.save(r);
                });

        ConsultationNote note = new ConsultationNote();
        note.setMedicalRecord(record);
        if (req.appointmentId() != null) {
            appointmentRepository.findById(req.appointmentId()).ifPresent(note::setAppointment);
        }
        note.setDoctor(doctor);
        note.setClinic(clinic);
        note.setChiefComplaint(req.chiefComplaint());
        note.setClinicalObservations(req.clinicalObservations());
        note.setDiagnosis(req.diagnosis());
        note.setTreatmentPlan(req.treatmentPlan());
        note.setVitalsJson(req.vitalsJson());
        noteRepository.save(note);

        if (req.vitalsJson() != null && !req.vitalsJson().isBlank()) {
            record.setLastVitalsJson(req.vitalsJson());
            record.setUpdatedAt(Instant.now());
            medicalRecordRepository.save(record);
        }

        auditService.record(actor, clinic.getId(), patientUserId,
                "CONSULTATION_NOTE_ADDED", "CONSULTATION_NOTE", note.getId().toString(), ipAddress,
                "Note clinique chiffrée ajoutée par Dr " + doctor.getUser().getLastName(), false);

        return toNoteDto(note);
    }

    @Transactional
    public Map<String, Object> triggerBreakGlassEmergencyAccess(
            AuthenticatedUser actor, UUID patientUserId, BreakGlassRequest req, String ipAddress) {
        if (actor.primaryRole() != SystemRole.DOCTOR) {
            throw ApiException.forbidden("L'accès d'urgence « bris de glace » est strictement réservé aux médecins (D7).");
        }
        UserAccount patient = userRepository.findById(patientUserId)
                .orElseThrow(() -> ApiException.notFound("Patient introuvable."));
        UserAccount doctorUser = userRepository.findById(actor.userId())
                .orElseThrow(() -> ApiException.notFound("Médecin introuvable."));
        Clinic clinic = clinicRepository.findById(req.clinicId())
                .orElseThrow(() -> ApiException.notFound("Établissement introuvable."));

        EmergencyAccessGrant grant = new EmergencyAccessGrant();
        grant.setPatient(patient);
        grant.setDoctorUser(doctorUser);
        grant.setClinic(clinic);
        grant.setJustification(req.justification().trim());
        grant.setExpiresAt(Instant.now().plus(emergencyAccessHours, ChronoUnit.HOURS));
        emergencyRepository.save(grant);

        // Journalisation critique (RG6, D7)
        auditService.record(actor, clinic.getId(), patientUserId,
                "EMERGENCY_BREAK_GLASS_TRIGGERED", "MEDICAL_RECORD", grant.getId().toString(), ipAddress,
                "URGENCE BRIS DE GLACE (" + emergencyAccessHours + "h) — Motif : " + grant.getJustification(), true);

        // Alerter les administrateurs de la clinique et le patient
        for (ClinicMembership cm : membershipRepository.findByClinicIdAndActiveTrue(clinic.getId())) {
            if (cm.getRoleInClinic() == SystemRole.CLINIC_ADMIN) {
                Notification alert = new Notification();
                alert.setRecipient(cm.getUser());
                alert.setClinic(clinic);
                alert.setChannel("WEB");
                alert.setCategory("SECURITY_BREAK_GLASS");
                alert.setTitle("Alerte Bris de glace — Accès médical d'urgence");
                alert.setContent("Dr " + doctorUser.getFullName() + " a déclenché un accès d'urgence sur le dossier de "
                        + patient.getFullName() + ". Motif : " + grant.getJustification());
                alert.setActionUrl("/admin-clinique");
                notificationRepository.save(alert);
            }
        }

        Notification patientAlert = new Notification();
        patientAlert.setRecipient(patient);
        patientAlert.setClinic(clinic);
        patientAlert.setChannel("WEB");
        patientAlert.setCategory("SECURITY_BREAK_GLASS");
        patientAlert.setTitle("Accès d'urgence à votre dossier médical");
        patientAlert.setContent("Dr " + doctorUser.getFullName() + " (" + clinic.getName()
                + ") a accédé à votre dossier en procédure d'urgence tracée.");
        patientAlert.setActionUrl("/parametres");
        notificationRepository.save(patientAlert);

        return Map.of(
                "grantId", grant.getId(),
                "expiresAt", grant.getExpiresAt().toString(),
                "message", "Accès d'urgence accordé pour " + emergencyAccessHours + " heures. L'administrateur et le patient ont été notifiés."
        );
    }

    @Transactional
    public Map<String, Object> uploadMedicalDocument(
            AuthenticatedUser actor,
            UUID patientUserId,
            UUID clinicId,
            UUID appointmentId,
            String category,
            String title,
            MultipartFile file,
            String ipAddress) {
        accessEvaluator.assertCanReadMedicalRecord(actor, patientUserId, ipAddress);

        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("EMPTY_FILE", "Aucun fichier n'a été transmis.");
        }
        if (file.getSize() > 10 * 1024 * 1024) {
            throw ApiException.badRequest("FILE_TOO_LARGE", "La taille maximale autorisée par document est de 10 Mo.");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("READ_ERROR", "Impossible de lire le fichier téléversé.");
        }

        String detectedMime = validateMagicBytesAndMime(bytes, file.getOriginalFilename());
        String checksum = CryptoService.sha256Hex(bytes);
        String storageKey = UUID.randomUUID() + sanitizeExtension(detectedMime);

        try {
            Files.createDirectories(storageRoot);
            Path target = storageRoot.resolve(storageKey).normalize();
            if (!target.startsWith(storageRoot)) {
                throw ApiException.badRequest("INVALID_PATH", "Chemin de stockage invalide.");
            }
            Files.write(target, bytes);
        } catch (IOException e) {
            throw new IllegalStateException("Échec de l'écriture sécurisée du document médical", e);
        }

        UserAccount patient = userRepository.findById(patientUserId)
                .orElseThrow(() -> ApiException.notFound("Patient introuvable."));
        UserAccount uploader = userRepository.findById(actor.userId())
                .orElseThrow(() -> ApiException.notFound("Utilisateur introuvable."));

        MedicalDocument doc = new MedicalDocument();
        doc.setPatient(patient);
        doc.setUploadedBy(uploader);
        if (clinicId != null) clinicRepository.findById(clinicId).ifPresent(doc::setClinic);
        if (appointmentId != null) appointmentRepository.findById(appointmentId).ifPresent(doc::setAppointment);
        doc.setCategory(category != null && !category.isBlank() ? category : "COMPTE_RENDU");
        doc.setTitle(title != null && !title.isBlank() ? title.trim() : "Document médical");
        doc.setOriginalFilename(file.getOriginalFilename() != null
                ? Paths.get(file.getOriginalFilename()).getFileName().toString() : "document");
        doc.setMimeType(detectedMime);
        doc.setSizeBytes(bytes.length);
        doc.setStorageKey(storageKey);
        doc.setSha256Checksum(checksum);
        // Honnetete technique (Section 18) : signature binaire MIME verifiee, pas de faux scan antivirus
        doc.setSecurityScanStatus("SIGNATURE_MIME_VERIFIEE_SANS_MOTEUR_AV");
        documentRepository.save(doc);

        auditService.record(actor, clinicId, patientUserId,
                "MEDICAL_DOCUMENT_UPLOADED", "MEDICAL_DOCUMENT", doc.getId().toString(), ipAddress,
                "Dépôt document (" + detectedMime + ", SHA-256=" + checksum.substring(0, 12) + "...)", false);

        return toDocumentDto(doc);
    }

    @Transactional
    public DownloadedFile downloadMedicalDocument(AuthenticatedUser actor, UUID documentId, String ipAddress) {
        MedicalDocument doc = documentRepository.findById(documentId)
                .orElseThrow(() -> ApiException.notFound("Document médical introuvable."));
        accessEvaluator.assertCanReadMedicalRecord(actor, doc.getPatient().getId(), ipAddress);

        Path path = storageRoot.resolve(doc.getStorageKey()).normalize();
        if (!path.startsWith(storageRoot) || !Files.exists(path)) {
            throw ApiException.notFound("Fichier physique introuvable dans l'espace sécurisé.");
        }
        try {
            byte[] bytes = Files.readAllBytes(path);
            auditService.record(actor, doc.getClinic() != null ? doc.getClinic().getId() : null,
                    doc.getPatient().getId(), "MEDICAL_DOCUMENT_DOWNLOADED",
                    "MEDICAL_DOCUMENT", doc.getId().toString(), ipAddress,
                    "Téléchargement autorisé de " + doc.getTitle(), false);
            return new DownloadedFile(doc.getOriginalFilename(), doc.getMimeType(), bytes);
        } catch (IOException e) {
            throw new IllegalStateException("Erreur de lecture du document médical", e);
        }
    }

    public record DownloadedFile(String filename, String mimeType, byte[] bytes) {}

    @Transactional(readOnly = true)
    public List<Map<String, Object>> searchMedicationCatalog(String query) {
        List<MedicationCatalogItem> items = (query == null || query.isBlank())
                ? catalogRepository.findAll()
                : catalogRepository.findByNameContainingIgnoreCaseOrActiveSubstanceContainingIgnoreCaseOrderByNameAsc(
                        query.trim(), query.trim());
        return items.stream().map(i -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", i.getId());
            m.put("cisCode", i.getCisCode());
            m.put("name", i.getName());
            m.put("activeSubstance", i.getActiveSubstance());
            m.put("allergenFamily", i.getAllergenFamily());
            m.put("formAndDosage", i.getFormAndDosage());
            m.put("defaultPosology", i.getDefaultPosology());
            m.put("interactionSubstances", i.getInteractionSubstances());
            return m;
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<String> evaluatePrescriptionSafety(UUID patientUserId, List<PrescriptionLineInput> lines) {
        List<String> alerts = new ArrayList<>();
        String patientAllergies = medicalRecordRepository.findByPatientId(patientUserId)
                .map(MedicalRecord::getAllergies)
                .orElse("");
        String ongoing = medicalRecordRepository.findByPatientId(patientUserId)
                .map(MedicalRecord::getOngoingTreatments)
                .orElse("");

        String normAllergies = normalize(patientAllergies);
        String normOngoing = normalize(ongoing);

        List<MedicationCatalogItem> allCatalog = catalogRepository.findAll();
        List<String> activeSubstancesInRx = new ArrayList<>();

        for (PrescriptionLineInput line : lines) {
            String normMed = normalize(line.medicationName());
            Optional<MedicationCatalogItem> matched = allCatalog.stream()
                    .filter(c -> normalize(c.getName()).contains(normMed)
                            || normMed.contains(normalize(c.getActiveSubstance())))
                    .findFirst();

            String substance = matched.map(MedicationCatalogItem::getActiveSubstance)
                    .orElse(line.activeSubstance() != null ? line.activeSubstance() : line.medicationName());
            String family = matched.map(MedicationCatalogItem::getAllergenFamily).orElse("");
            activeSubstancesInRx.add(normalize(substance));

            // 1. Verification allergie patient (D3)
            if (!normAllergies.isBlank()) {
                if ((!substance.isBlank() && normAllergies.contains(normalize(substance)))
                        || (!family.isBlank() && overlapsTokens(normAllergies, normalize(family)))
                        || overlapsTokens(normAllergies, normMed)) {
                    alerts.add("ALERTE ALLERGIE : Le dossier patient signale une allergie (« " + patientAllergies
                            + " ») incompatible avec " + line.medicationName() + " (" + substance + ").");
                }
            }

            // 2. Verification interactions avec traitements en cours ou autres lignes (D3)
            if (matched.isPresent() && matched.get().getInteractionSubstances() != null) {
                for (String inter : matched.get().getInteractionSubstances().split(",")) {
                    String normInter = normalize(inter);
                    if (normInter.isBlank()) continue;
                    if (normOngoing.contains(normInter)) {
                        alerts.add("INTERACTION MÉDICAMENTEUSE : " + line.medicationName()
                                + " interagit avec le traitement en cours (« " + inter.trim() + " »).");
                    }
                    for (PrescriptionLineInput other : lines) {
                        if (other != line && (normalize(other.medicationName()).contains(normInter)
                                || (other.activeSubstance() != null && normalize(other.activeSubstance()).contains(normInter)))) {
                            alerts.add("INTERACTION ENTRE LIGNES : Association à risque entre "
                                    + line.medicationName() + " et " + other.medicationName() + " (" + inter.trim() + ").");
                        }
                    }
                }
            }
        }
        return alerts.stream().distinct().toList();
    }

    @Transactional
    public Map<String, Object> createPrescription(
            AuthenticatedUser actor, SavePrescriptionRequest req, String ipAddress) {
        if (actor.primaryRole() != SystemRole.DOCTOR) {
            throw ApiException.forbidden("Seul un médecin peut créer ou signer une ordonnance.");
        }
        accessEvaluator.assertCanReadMedicalRecord(actor, req.patientUserId(), ipAddress);

        DoctorProfile doctor = doctorRepository.findByUserId(actor.userId())
                .orElseThrow(() -> ApiException.forbidden("Profil médecin introuvable."));
        UserAccount patient = userRepository.findById(req.patientUserId())
                .orElseThrow(() -> ApiException.notFound("Patient introuvable."));
        Clinic clinic = clinicRepository.findById(req.clinicId())
                .orElseThrow(() -> ApiException.notFound("Établissement introuvable."));

        List<String> safetyAlerts = evaluatePrescriptionSafety(req.patientUserId(), req.lines());
        boolean hasAllergyAlert = safetyAlerts.stream().anyMatch(a -> a.startsWith("ALERTE ALLERGIE"));
        if (hasAllergyAlert && req.signImmediately()
                && (req.allergyOverrideReason() == null || req.allergyOverrideReason().trim().length() < 10)) {
            throw ApiException.conflict("ALLERGY_SAFETY_BLOCK",
                    String.join(" ", safetyAlerts) + " Retirez la spécialité contre-indiquée ou fournissez une justification médicale explicite.");
        }

        Prescription p = new Prescription();
        p.setPatient(patient);
        if (req.dependentId() != null) {
            dependentRepository.findById(req.dependentId()).ifPresent(p::setDependent);
        }
        p.setDoctor(doctor);
        p.setClinic(clinic);
        if (req.appointmentId() != null) {
            appointmentRepository.findById(req.appointmentId()).ifPresent(p::setAppointment);
        }
        p.setVersionNumber(1);
        p.setGeneralInstructions(req.generalInstructions());
        p.setAllergyOverrideReason(req.allergyOverrideReason());
        p.setValidUntil(LocalDate.now().plusMonths(3));

        populateLines(p, req.lines());

        if (req.signImmediately()) {
            applyElectronicSignature(p);
        } else {
            p.setStatus(PrescriptionStatus.DRAFT);
        }

        prescriptionRepository.saveAndFlush(p);

        auditService.record(actor, clinic.getId(), patient.getId(),
                req.signImmediately() ? "PRESCRIPTION_CREATED_AND_SIGNED" : "PRESCRIPTION_DRAFT_SAVED",
                "PRESCRIPTION", p.getId().toString(), ipAddress,
                "Ordonnance v" + p.getVersionNumber() + " (" + p.getLines().size() + " ligne(s))", false);

        return toPrescriptionDto(p, safetyAlerts);
    }

    @Transactional
    public Map<String, Object> signDraftPrescription(AuthenticatedUser actor, UUID prescriptionId, String ipAddress) {
        if (actor.primaryRole() != SystemRole.DOCTOR) {
            throw ApiException.forbidden("Signature réservée au médecin prescripteur.");
        }
        Prescription p = prescriptionRepository.findById(prescriptionId)
                .orElseThrow(() -> ApiException.notFound("Ordonnance introuvable."));
        if (!p.getDoctor().getUser().getId().equals(actor.userId())) {
            throw ApiException.forbidden("Seul l'auteur de l'ordonnance peut la signer.");
        }
        if (p.getStatus() != PrescriptionStatus.DRAFT) {
            throw ApiException.conflict("ALREADY_SIGNED", "Cette ordonnance est déjà signée et immuable (RG4).");
        }

        applyElectronicSignature(p);
        prescriptionRepository.saveAndFlush(p);

        auditService.record(actor, p.getClinic().getId(), p.getPatient().getId(),
                "PRESCRIPTION_SIGNED", "PRESCRIPTION", p.getId().toString(), ipAddress,
                "Signature v" + p.getVersionNumber() + " code=" + p.getVerificationCode(), false);

        return toPrescriptionDto(p, List.of());
    }

    @Transactional
    public Map<String, Object> amendSignedPrescription(
            AuthenticatedUser actor, UUID originalId, SavePrescriptionRequest req, String ipAddress) {
        if (actor.primaryRole() != SystemRole.DOCTOR) {
            throw ApiException.forbidden("Amendement réservé au médecin.");
        }
        Prescription original = prescriptionRepository.findById(originalId)
                .orElseThrow(() -> ApiException.notFound("Ordonnance originale introuvable."));
        if (original.getStatus() == PrescriptionStatus.DRAFT) {
            throw ApiException.badRequest("NOT_SIGNED_YET", "L'ordonnance est encore en brouillon.");
        }

        // RG4 & REC4 : L'ordonnance signee reste intacte (statut SUPERSEDED) et une nouvelle version v+1 liee est creee
        original.setStatus(PrescriptionStatus.SUPERSEDED);
        prescriptionRepository.saveAndFlush(original);

        List<String> safetyAlerts = evaluatePrescriptionSafety(original.getPatient().getId(), req.lines());
        boolean hasAllergy = safetyAlerts.stream().anyMatch(a -> a.startsWith("ALERTE ALLERGIE"));
        if (hasAllergy && (req.allergyOverrideReason() == null || req.allergyOverrideReason().trim().length() < 10)) {
            throw ApiException.conflict("ALLERGY_SAFETY_BLOCK", String.join(" ", safetyAlerts));
        }

        Prescription next = new Prescription();
        next.setPatient(original.getPatient());
        next.setDependent(original.getDependent());
        next.setDoctor(original.getDoctor());
        next.setClinic(original.getClinic());
        next.setAppointment(original.getAppointment());
        next.setPreviousVersion(original);
        next.setVersionNumber(original.getVersionNumber() + 1);
        next.setGeneralInstructions(req.generalInstructions());
        next.setAllergyOverrideReason(req.allergyOverrideReason());
        next.setValidUntil(LocalDate.now().plusMonths(3));
        populateLines(next, req.lines());
        applyElectronicSignature(next);
        prescriptionRepository.saveAndFlush(next);

        auditService.record(actor, next.getClinic().getId(), next.getPatient().getId(),
                "PRESCRIPTION_AMENDED_NEW_VERSION", "PRESCRIPTION", next.getId().toString(), ipAddress,
                "Amendement de " + original.getId() + " -> création version immuable v" + next.getVersionNumber(), false);

        return toPrescriptionDto(next, safetyAlerts);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPrescriptions(AuthenticatedUser actor, UUID patientFilter, String ipAddress) {
        if (actor.primaryRole() == SystemRole.SECRETARY
                || actor.primaryRole() == SystemRole.CLINIC_ADMIN
                || actor.primaryRole() == SystemRole.SUPER_ADMIN) {
            throw ApiException.forbidden("Accès aux prescriptions interdit aux rôles administratifs (RG2).");
        }
        List<Prescription> list;
        if (actor.primaryRole() == SystemRole.PATIENT) {
            list = prescriptionRepository.findByPatientIdOrderByCreatedAtDesc(actor.userId());
        } else {
            DoctorProfile doc = doctorRepository.findByUserId(actor.userId())
                    .orElseThrow(() -> ApiException.forbidden("Profil médecin introuvable."));
            if (patientFilter != null) {
                accessEvaluator.assertCanReadMedicalRecord(actor, patientFilter, ipAddress);
                list = prescriptionRepository.findByPatientIdOrderByCreatedAtDesc(patientFilter);
            } else {
                list = prescriptionRepository.findByDoctorIdOrderByCreatedAtDesc(doc.getId());
            }
        }
        return list.stream().map(p -> toPrescriptionDto(p, List.of())).toList();
    }

    @Transactional
    public byte[] renderPrescriptionPdf(AuthenticatedUser actor, UUID prescriptionId, String baseUrl, String ipAddress) {
        Prescription p = prescriptionRepository.findById(prescriptionId)
                .orElseThrow(() -> ApiException.notFound("Ordonnance introuvable."));
        accessEvaluator.assertCanReadMedicalRecord(actor, p.getPatient().getId(), ipAddress);

        auditService.record(actor, p.getClinic().getId(), p.getPatient().getId(),
                "PRESCRIPTION_PDF_DOWNLOADED", "PRESCRIPTION", p.getId().toString(), ipAddress,
                "Génération PDF ordonnance v" + p.getVersionNumber(), false);
        return pdfGeneratorService.generatePrescriptionPdf(p, baseUrl);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> verifyPrescriptionPublicly(String verificationCode) {
        Prescription p = prescriptionRepository.findByVerificationCode(verificationCode.trim())
                .orElseThrow(() -> ApiException.notFound("Aucune ordonnance signée ne correspond à ce code de vérification."));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("authentic", true);
        out.put("verificationCode", p.getVerificationCode());
        out.put("status", p.getStatus().name());
        out.put("currentlyActiveVersion", p.getStatus() == PrescriptionStatus.SIGNED);
        out.put("versionNumber", p.getVersionNumber());
        out.put("clinicName", p.getClinic().getName());
        out.put("clinicCity", p.getClinic().getCity());
        out.put("doctorName", "Dr " + p.getDoctor().getUser().getFullName());
        out.put("doctorLicense", p.getDoctor().getLicenseNumber());
        out.put("patientInitials", maskInitials(p.getPatient()));
        out.put("linesCount", p.getLines().size());
        out.put("signedAt", p.getSignedAt());
        out.put("validUntil", p.getValidUntil());
        out.put("signatureHash", p.getSignatureHash());
        out.put("signatureNature", "Signature électronique applicative de démonstration (empreinte SHA-256 horodatée)");
        return out;
    }

    private void populateLines(Prescription p, List<PrescriptionLineInput> inputs) {
        p.getLines().clear();
        int order = 1;
        for (PrescriptionLineInput in : inputs) {
            PrescriptionLine line = new PrescriptionLine();
            line.setPrescription(p);
            line.setLineOrder(order++);
            line.setMedicationName(in.medicationName().trim());
            line.setActiveSubstance(in.activeSubstance());
            line.setDosage(in.dosage().trim());
            line.setPosology(in.posology().trim());
            line.setAdministrationRoute(in.administrationRoute() != null && !in.administrationRoute().isBlank()
                    ? in.administrationRoute().trim() : "Voie orale");
            line.setDurationDays(in.durationDays());
            line.setSpecificInstructions(in.specificInstructions());
            p.getLines().add(line);
        }
    }

    private void applyElectronicSignature(Prescription p) {
        Instant now = Instant.now();
        StringBuilder canonical = new StringBuilder();
        canonical.append(p.getId()).append("|v").append(p.getVersionNumber())
                .append("|").append(p.getDoctor().getLicenseNumber())
                .append("|").append(p.getPatient().getId())
                .append("|").append(now.toEpochMilli());
        for (PrescriptionLine l : p.getLines()) {
            canonical.append("|").append(l.getMedicationName()).append(":").append(l.getDosage())
                    .append(":").append(l.getPosology()).append(":").append(l.getDurationDays());
        }
        String hash = CryptoService.sha256Hex(canonical.toString());
        String code = "RX-" + LocalDate.now().getYear() + "-" + hash.substring(0, 10).toUpperCase();
        p.setStatus(PrescriptionStatus.SIGNED);
        p.setSignedAt(now);
        p.setSignatureHash(hash);
        p.setVerificationCode(code);
    }

    private String validateMagicBytesAndMime(byte[] bytes, String filename) {
        if (bytes.length >= 4
                && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F') {
            return "application/pdf";
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G') {
            return "image/png";
        }
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        throw ApiException.badRequest("UNSAFE_FILE_TYPE",
                "Format refusé : seuls les documents PDF, PNG et JPEG authentifiés par leur signature binaire sont acceptés.");
    }

    private String sanitizeExtension(String mime) {
        return switch (mime) {
            case "application/pdf" -> ".pdf";
            case "image/png" -> ".png";
            case "image/jpeg" -> ".jpg";
            default -> ".bin";
        };
    }

    private String normalize(String s) {
        if (s == null) return "";
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase();
    }

    private boolean overlapsTokens(String hay, String needleGroup) {
        for (String token : needleGroup.split("[/,\\s]+")) {
            if (token.length() >= 4 && hay.contains(token)) {
                return true;
            }
        }
        return false;
    }

    private String maskInitials(UserAccount u) {
        String f = u.getFirstName() != null && !u.getFirstName().isEmpty() ? u.getFirstName().substring(0, 1) + "." : "";
        String l = u.getLastName() != null && !u.getLastName().isEmpty() ? u.getLastName().substring(0, 1) + "." : "";
        return (f + " " + l).trim();
    }

    private Map<String, Object> toNoteDto(ConsultationNote n) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", n.getId());
        m.put("appointmentId", n.getAppointment() != null ? n.getAppointment().getId() : null);
        m.put("doctorId", n.getDoctor().getId());
        m.put("doctorName", "Dr " + n.getDoctor().getUser().getFullName());
        m.put("clinicName", n.getClinic().getName());
        m.put("chiefComplaint", n.getChiefComplaint());
        m.put("clinicalObservations", n.getClinicalObservations());
        m.put("diagnosis", n.getDiagnosis());
        m.put("treatmentPlan", n.getTreatmentPlan());
        m.put("vitalsJson", n.getVitalsJson());
        m.put("createdAt", n.getCreatedAt());
        return m;
    }

    private Map<String, Object> toDocumentDto(MedicalDocument d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", d.getId());
        m.put("category", d.getCategory());
        m.put("title", d.getTitle());
        m.put("originalFilename", d.getOriginalFilename());
        m.put("mimeType", d.getMimeType());
        m.put("sizeBytes", d.getSizeBytes());
        m.put("sha256Checksum", d.getSha256Checksum());
        m.put("securityScanStatus", d.getSecurityScanStatus());
        m.put("clinicName", d.getClinic() != null ? d.getClinic().getName() : null);
        m.put("createdAt", d.getCreatedAt());
        return m;
    }

    private Map<String, Object> toPrescriptionDto(Prescription p, List<String> alerts) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("patientUserId", p.getPatient().getId());
        m.put("patientName", p.getPatient().getFullName());
        m.put("dependentName", p.getDependent() != null ? p.getDependent().getFullName() : null);
        m.put("doctorId", p.getDoctor().getId());
        m.put("doctorName", "Dr " + p.getDoctor().getUser().getFullName());
        m.put("doctorLicense", p.getDoctor().getLicenseNumber());
        m.put("doctorSpecialty", p.getDoctor().getSpecialtyName());
        m.put("clinicId", p.getClinic().getId());
        m.put("clinicName", p.getClinic().getName());
        m.put("appointmentId", p.getAppointment() != null ? p.getAppointment().getId() : null);
        m.put("versionNumber", p.getVersionNumber());
        m.put("previousVersionId", p.getPreviousVersion() != null ? p.getPreviousVersion().getId() : null);
        m.put("status", p.getStatus().name());
        m.put("generalInstructions", p.getGeneralInstructions());
        m.put("safetyAlerts", alerts);
        m.put("signatureHash", p.getSignatureHash());
        m.put("verificationCode", p.getVerificationCode());
        m.put("signedAt", p.getSignedAt());
        m.put("validUntil", p.getValidUntil());
        m.put("createdAt", p.getCreatedAt());
        m.put("lines", p.getLines().stream().map(l -> Map.<String, Object>of(
                "id", l.getId(),
                "lineOrder", l.getLineOrder(),
                "medicationName", l.getMedicationName(),
                "activeSubstance", l.getActiveSubstance() != null ? l.getActiveSubstance() : "",
                "dosage", l.getDosage(),
                "posology", l.getPosology(),
                "administrationRoute", l.getAdministrationRoute(),
                "durationDays", l.getDurationDays(),
                "specificInstructions", l.getSpecificInstructions() != null ? l.getSpecificInstructions() : ""
        )).toList());
        return m;
    }
}
