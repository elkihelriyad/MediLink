package ma.ensasafi.medilink.service;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import ma.ensasafi.medilink.audit.AuditService;
import ma.ensasafi.medilink.common.ApiException;
import ma.ensasafi.medilink.domain.entity.*;
import ma.ensasafi.medilink.domain.enums.AppointmentMode;
import ma.ensasafi.medilink.domain.enums.AppointmentStatus;
import ma.ensasafi.medilink.domain.enums.PaymentStatus;
import ma.ensasafi.medilink.domain.enums.SystemRole;
import ma.ensasafi.medilink.domain.repository.*;
import ma.ensasafi.medilink.security.AuthenticatedUser;
import ma.ensasafi.medilink.security.TotpService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class AdminAndAnalyticsService {

    public record CreateClinicRequest(
            @NotBlank String code,
            @NotBlank String name,
            @NotBlank String city,
            @NotBlank String address,
            @NotBlank String phone,
            @NotBlank @Email String email,
            int cancellationCutoffHours,
            @NotNull BigDecimal lateCancellationFeeMad
    ) {}

    public record CreateStaffMemberRequest(
            @NotNull UUID clinicId,
            @NotBlank @Email String email,
            @NotBlank String password,
            @NotBlank String firstName,
            @NotBlank String lastName,
            String phone,
            @NotNull SystemRole role,
            String licenseNumber,
            String specialtyCode,
            String specialtyName,
            BigDecimal consultationFeeMad,
            BigDecimal teleconsultationFeeMad
    ) {}

    public record CreateMedicalActRequest(
            @NotNull UUID clinicId,
            @NotBlank String code,
            @NotBlank String label,
            int durationMinutes,
            @NotNull BigDecimal priceMad,
            boolean teleconsultationCompatible,
            BigDecimal insuranceConventionRate
    ) {}

    private final ClinicRepository clinicRepository;
    private final ClinicMembershipRepository membershipRepository;
    private final UserAccountRepository userRepository;
    private final DoctorProfileRepository doctorRepository;
    private final MedicalActRepository medicalActRepository;
    private final AppointmentRepository appointmentRepository;
    private final PaymentTransactionRepository paymentRepository;
    private final TeleconsultationSessionRepository teleSessionRepository;
    private final AuditLogRepository auditLogRepository;
    private final EmergencyAccessGrantRepository emergencyRepository;
    private final PasswordEncoder passwordEncoder;
    private final TotpService totpService;
    private final AuditService auditService;

    public AdminAndAnalyticsService(
            ClinicRepository clinicRepository,
            ClinicMembershipRepository membershipRepository,
            UserAccountRepository userRepository,
            DoctorProfileRepository doctorRepository,
            MedicalActRepository medicalActRepository,
            AppointmentRepository appointmentRepository,
            PaymentTransactionRepository paymentRepository,
            TeleconsultationSessionRepository teleSessionRepository,
            AuditLogRepository auditLogRepository,
            EmergencyAccessGrantRepository emergencyRepository,
            PasswordEncoder passwordEncoder,
            TotpService totpService,
            AuditService auditService) {
        this.clinicRepository = clinicRepository;
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
        this.doctorRepository = doctorRepository;
        this.medicalActRepository = medicalActRepository;
        this.appointmentRepository = appointmentRepository;
        this.paymentRepository = paymentRepository;
        this.teleSessionRepository = teleSessionRepository;
        this.auditLogRepository = auditLogRepository;
        this.emergencyRepository = emergencyRepository;
        this.passwordEncoder = passwordEncoder;
        this.totpService = totpService;
        this.auditService = auditService;
    }

    @Transactional
    public Map<String, Object> createClinic(AuthenticatedUser actor, CreateClinicRequest req, String ipAddress) {
        if (actor.primaryRole() != SystemRole.SUPER_ADMIN) {
            throw ApiException.forbidden("Création d'établissement réservée au super-administrateur.");
        }
        if (clinicRepository.findByCode(req.code().trim().toUpperCase()).isPresent()) {
            throw ApiException.conflict("CLINIC_CODE_EXISTS", "Ce code d'établissement est déjà utilisé.");
        }
        Clinic c = new Clinic();
        c.setCode(req.code().trim().toUpperCase());
        c.setName(req.name().trim());
        c.setCity(req.city().trim());
        c.setAddress(req.address().trim());
        c.setPhone(req.phone().trim());
        c.setEmail(req.email().trim().toLowerCase());
        c.setCancellationCutoffHours(req.cancellationCutoffHours() > 0 ? req.cancellationCutoffHours() : 24);
        c.setLateCancellationFeeMad(req.lateCancellationFeeMad());
        clinicRepository.save(c);

        auditService.record(actor, c.getId(), null, "CLINIC_CREATED",
                "CLINIC", c.getId().toString(), ipAddress, "Nouvel établissement : " + c.getName(), false);
        return Map.of("id", c.getId(), "code", c.getCode(), "name", c.getName(), "city", c.getCity());
    }

    @Transactional
    public Map<String, Object> createStaffMember(AuthenticatedUser actor, CreateStaffMemberRequest req, String ipAddress) {
        if (actor.primaryRole() != SystemRole.CLINIC_ADMIN && actor.primaryRole() != SystemRole.SUPER_ADMIN) {
            throw ApiException.forbidden("Gestion du personnel réservée à l'administration.");
        }
        if (!actor.hasAccessToClinic(req.clinicId())) {
            throw ApiException.forbidden("Établissement non autorisé.");
        }
        if (req.role() == SystemRole.PATIENT || (req.role() == SystemRole.SUPER_ADMIN && actor.primaryRole() != SystemRole.SUPER_ADMIN)) {
            throw ApiException.badRequest("INVALID_STAFF_ROLE", "Rôle de personnel invalide.");
        }

        Clinic clinic = clinicRepository.findById(req.clinicId())
                .orElseThrow(() -> ApiException.notFound("Clinique introuvable."));

        UserAccount user = userRepository.findByEmailIgnoreCase(req.email().trim())
                .orElseGet(() -> {
                    UserAccount u = new UserAccount();
                    u.setEmail(req.email().trim().toLowerCase());
                    u.setPasswordHash(passwordEncoder.encode(req.password()));
                    u.setFirstName(req.firstName().trim());
                    u.setLastName(req.lastName().trim());
                    u.setPhone(req.phone());
                    u.setPrimaryRole(req.role());
                    u.setEmailVerified(true);
                    if (req.role().requiresMandatory2fa()) {
                        u.setTwoFactorEnabled(true);
                        u.setTotpSecret(totpService.generateBase32Secret());
                    }
                    return userRepository.save(u);
                });

        if (!membershipRepository.existsByUserIdAndClinicIdAndActiveTrue(user.getId(), clinic.getId())) {
            ClinicMembership cm = new ClinicMembership();
            cm.setUser(user);
            cm.setClinic(clinic);
            cm.setRoleInClinic(req.role());
            membershipRepository.save(cm);
        }

        if (req.role() == SystemRole.DOCTOR && doctorRepository.findByUserId(user.getId()).isEmpty()) {
            DoctorProfile doc = new DoctorProfile();
            doc.setUser(user);
            doc.setLicenseNumber(req.licenseNumber() != null && !req.licenseNumber().isBlank()
                    ? req.licenseNumber() : "ORD-MA-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
            doc.setSpecialtyCode(req.specialtyCode() != null ? req.specialtyCode() : "MED_GEN");
            doc.setSpecialtyName(req.specialtyName() != null ? req.specialtyName() : "Médecine générale");
            doc.setConsultationFeeMad(req.consultationFeeMad() != null ? req.consultationFeeMad() : new BigDecimal("300.00"));
            doc.setTeleconsultationFeeMad(req.teleconsultationFeeMad() != null ? req.teleconsultationFeeMad() : new BigDecimal("250.00"));
            doctorRepository.save(doc);
        }

        auditService.record(actor, clinic.getId(), null, "STAFF_ASSIGNED",
                "USER", user.getId().toString(), ipAddress,
                "Affectation " + req.role() + " sur " + clinic.getCode(), false);

        return Map.of("userId", user.getId(), "email", user.getEmail(), "role", req.role().name(), "clinicName", clinic.getName());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listClinicStaff(AuthenticatedUser actor, UUID clinicId) {
        if (actor.primaryRole() != SystemRole.CLINIC_ADMIN
                && actor.primaryRole() != SystemRole.SUPER_ADMIN
                && actor.primaryRole() != SystemRole.SECRETARY) {
            throw ApiException.forbidden("Consultation de l'annuaire interne réservée à l'administration.");
        }
        List<ClinicMembership> memberships;
        if (actor.primaryRole() == SystemRole.SUPER_ADMIN && clinicId == null) {
            memberships = membershipRepository.findAll();
        } else {
            UUID target = clinicId != null ? clinicId : actor.authorizedClinicIds().stream().findFirst().orElse(null);
            if (target == null || !actor.hasAccessToClinic(target)) {
                throw ApiException.forbidden("Établissement hors de votre périmètre.");
            }
            memberships = membershipRepository.findByClinicIdAndActiveTrue(target);
        }

        // Strictement aucune donnee clinique dans ce tableau (GUIDE.md 13-Administration & RG2)
        return memberships.stream().map(cm -> {
            UserAccount u = cm.getUser();
            Optional<DoctorProfile> doc = doctorRepository.findByUserId(u.getId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("membershipId", cm.getId());
            m.put("userId", u.getId());
            m.put("fullName", doc.isPresent() ? "Dr " + u.getFullName() : u.getFullName());
            m.put("email", u.getEmail());
            m.put("phone", u.getPhone());
            m.put("role", cm.getRoleInClinic().name());
            m.put("clinicId", cm.getClinic().getId());
            m.put("clinicCode", cm.getClinic().getCode());
            m.put("clinicName", cm.getClinic().getName());
            m.put("specialtyName", doc.map(DoctorProfile::getSpecialtyName).orElse("Administration / Accueil"));
            m.put("licenseNumber", doc.map(DoctorProfile::getLicenseNumber).orElse("—"));
            m.put("twoFactorEnabled", u.isTwoFactorEnabled());
            m.put("active", u.isActive() && cm.isActive());
            return m;
        }).toList();
    }

    @Transactional
    public Map<String, Object> createMedicalAct(AuthenticatedUser actor, CreateMedicalActRequest req) {
        if (actor.primaryRole() != SystemRole.CLINIC_ADMIN && actor.primaryRole() != SystemRole.SUPER_ADMIN) {
            throw ApiException.forbidden("Configuration tarifaire réservée aux administrateurs.");
        }
        if (!actor.hasAccessToClinic(req.clinicId())) {
            throw ApiException.forbidden("Établissement non autorisé.");
        }
        Clinic clinic = clinicRepository.findById(req.clinicId())
                .orElseThrow(() -> ApiException.notFound("Clinique introuvable."));
        MedicalAct act = new MedicalAct();
        act.setClinic(clinic);
        act.setCode(req.code().trim().toUpperCase());
        act.setLabel(req.label().trim());
        act.setDurationMinutes(req.durationMinutes() >= 10 ? req.durationMinutes() : 30);
        act.setPriceMad(req.priceMad());
        act.setTeleconsultationCompatible(req.teleconsultationCompatible());
        act.setInsuranceConventionRate(req.insuranceConventionRate() != null ? req.insuranceConventionRate() : BigDecimal.ZERO);
        medicalActRepository.save(act);
        return Map.of("id", act.getId(), "code", act.getCode(), "label", act.getLabel(), "priceMad", act.getPriceMad());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> computeRealAnalytics(AuthenticatedUser actor, UUID clinicId) {
        if (actor.primaryRole() != SystemRole.CLINIC_ADMIN
                && actor.primaryRole() != SystemRole.SUPER_ADMIN
                && actor.primaryRole() != SystemRole.SECRETARY
                && actor.primaryRole() != SystemRole.DOCTOR) {
            throw ApiException.forbidden("Accès aux indicateurs opérationnels refusé.");
        }

        UUID effectiveClinic = clinicId;
        if (actor.primaryRole() != SystemRole.SUPER_ADMIN && effectiveClinic == null) {
            effectiveClinic = actor.authorizedClinicIds().stream().findFirst().orElse(null);
        }
        if (effectiveClinic != null && !actor.hasAccessToClinic(effectiveClinic)) {
            throw ApiException.forbidden("Établissement hors périmètre.");
        }

        LocalDateTime windowStart = LocalDate.now().minusDays(30).atStartOfDay();
        LocalDateTime windowEnd = LocalDate.now().plusDays(30).atStartOfDay();

        List<Appointment> appts = effectiveClinic != null
                ? appointmentRepository.findByClinicIdAndStartTimeBetweenOrderByStartTimeAsc(effectiveClinic, windowStart, windowEnd)
                : appointmentRepository.findByStartTimeBetweenOrderByStartTimeAsc(windowStart, windowEnd);

        long totalScheduled = appts.stream()
                .filter(a -> a.getStatus() != AppointmentStatus.EXPIRED && a.getStatus() != AppointmentStatus.CANCELLED)
                .count();
        long noShows = appts.stream().filter(a -> a.getStatus() == AppointmentStatus.NO_SHOW).count();
        long videoCount = appts.stream()
                .filter(a -> a.getStatus() != AppointmentStatus.EXPIRED && a.getStatus() != AppointmentStatus.CANCELLED)
                .filter(a -> a.getMode() == AppointmentMode.VIDEO)
                .count();
        long inPersonCount = Math.max(0, totalScheduled - videoCount);

        List<PaymentTransaction> txs = effectiveClinic != null
                ? paymentRepository.findByClinicIdOrderByCreatedAtDesc(effectiveClinic)
                : paymentRepository.findAll();

        BigDecimal netRevenueMad = txs.stream()
                .filter(t -> t.getStatus() == PaymentStatus.PAID || t.getStatus() == PaymentStatus.PARTIALLY_REFUNDED)
                .map(t -> t.getAmountMad().subtract(t.getRefundedAmountMad()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        double noShowRatePct = totalScheduled > 0
                ? BigDecimal.valueOf((noShows * 100.0) / totalScheduled).setScale(1, RoundingMode.HALF_UP).doubleValue()
                : 0.0;
        double videoSharePct = totalScheduled > 0
                ? BigDecimal.valueOf((videoCount * 100.0) / totalScheduled).setScale(1, RoundingMode.HALF_UP).doubleValue()
                : 0.0;

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalClinicsCount", clinicRepository.count());
        stats.put("totalDoctorsCount", doctorRepository.count());
        stats.put("totalPatientsCount", userRepository.findByPrimaryRoleOrderByLastNameAsc(SystemRole.PATIENT).size());
        stats.put("activeAppointmentsWindow", totalScheduled);
        stats.put("noShowCount", noShows);
        stats.put("noShowRatePercent", noShowRatePct);
        stats.put("videoConsultationsCount", videoCount);
        stats.put("inPersonConsultationsCount", inPersonCount);
        stats.put("videoSharePercent", videoSharePct);
        stats.put("netRevenueMad", netRevenueMad);
        stats.put("securityAnomalyAlertsCount", auditLogRepository.findTop100ByAnomalyAlertTrueOrderByIdDesc().size());
        stats.put("emergencyBreakGlassCount", effectiveClinic != null
                ? emergencyRepository.findByClinicIdOrderByGrantedAtDesc(effectiveClinic).size()
                : emergencyRepository.count());
        return stats;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAuditLogs(AuthenticatedUser actor, UUID clinicId) {
        if (actor.primaryRole() != SystemRole.CLINIC_ADMIN && actor.primaryRole() != SystemRole.SUPER_ADMIN) {
            throw ApiException.forbidden("Consultation du journal d'audit réservée aux administrateurs.");
        }
        List<AuditLog> logs;
        if (actor.primaryRole() == SystemRole.SUPER_ADMIN && clinicId == null) {
            logs = auditLogRepository.findTop200ByOrderByIdDesc();
        } else {
            UUID target = clinicId != null ? clinicId : actor.authorizedClinicIds().stream().findFirst().orElse(null);
            if (target == null || !actor.hasAccessToClinic(target)) {
                throw ApiException.forbidden("Établissement hors périmètre.");
            }
            logs = auditLogRepository.findTop200ByClinicIdOrderByIdDesc(target);
        }
        return logs.stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("actorEmail", a.getActorEmail());
            m.put("actorRole", a.getActorRole());
            m.put("clinicId", a.getClinicId());
            m.put("action", a.getAction());
            m.put("resourceType", a.getResourceType());
            m.put("resourceId", a.getResourceId());
            m.put("ipAddress", a.getIpAddress());
            m.put("details", a.getDetails());
            m.put("anomalyAlert", a.isAnomalyAlert());
            m.put("previousHash", a.getPreviousHash());
            m.put("entryHash", a.getEntryHash());
            m.put("occurredAt", a.getOccurredAt());
            return m;
        }).toList();
    }
}
