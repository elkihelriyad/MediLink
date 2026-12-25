package ma.ensasafi.medilink.service;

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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class SchedulingAndBookingService {

    public record CreateScheduleRequest(
            @NotNull UUID clinicId,
            int dayOfWeek,
            @NotNull LocalTime startTime,
            @NotNull LocalTime endTime,
            int slotDurationMinutes,
            @NotNull AppointmentMode allowedMode
    ) {}

    public record CreateExceptionRequest(
            UUID clinicId,
            @NotNull LocalDateTime startDatetime,
            @NotNull LocalDateTime endDatetime,
            @NotNull String reason,
            String exceptionType
    ) {}

    public record BookAppointmentRequest(
            @NotNull UUID doctorId,
            @NotNull UUID clinicId,
            UUID patientUserId,
            UUID dependentId,
            UUID medicalActId,
            String additionalActLabel,
            Integer additionalDurationMinutes,
            @NotNull LocalDateTime startTime,
            Integer customDurationMinutes,
            @NotNull AppointmentMode mode,
            String reason,
            String insuranceDeclared,
            Integer recurringWeeks,
            Boolean confirmImmediatelyAtDesk
    ) {}

    public record RescheduleRequest(
            @NotNull LocalDateTime newStartTime,
            @NotNull LocalDateTime newEndTime,
            UUID clinicId
    ) {}

    public record CancelRequest(String reason) {}

    public record JoinWaitlistRequest(
            @NotNull UUID doctorId,
            @NotNull UUID clinicId,
            @NotNull LocalDate preferredDate,
            @NotNull AppointmentMode mode,
            String notes
    ) {}

    private final ClinicRepository clinicRepository;
    private final DoctorProfileRepository doctorRepository;
    private final ClinicMembershipRepository membershipRepository;
    private final WorkingScheduleRepository scheduleRepository;
    private final ScheduleExceptionRepository exceptionRepository;
    private final MedicalActRepository medicalActRepository;
    private final AppointmentRepository appointmentRepository;
    private final WaitlistEntryRepository waitlistRepository;
    private final UserAccountRepository userRepository;
    private final DependentProfileRepository dependentRepository;
    private final PaymentTransactionRepository paymentRepository;
    private final TeleconsultationSessionRepository teleSessionRepository;
    private final NotificationRepository notificationRepository;
    private final JdbcTemplate jdbcTemplate;
    private final AuditService auditService;
    private final int bookingLockMinutes;
    private final int waitlistOfferMinutes;

    public SchedulingAndBookingService(
            ClinicRepository clinicRepository,
            DoctorProfileRepository doctorRepository,
            ClinicMembershipRepository membershipRepository,
            WorkingScheduleRepository scheduleRepository,
            ScheduleExceptionRepository exceptionRepository,
            MedicalActRepository medicalActRepository,
            AppointmentRepository appointmentRepository,
            WaitlistEntryRepository waitlistRepository,
            UserAccountRepository userRepository,
            DependentProfileRepository dependentRepository,
            PaymentTransactionRepository paymentRepository,
            TeleconsultationSessionRepository teleSessionRepository,
            NotificationRepository notificationRepository,
            JdbcTemplate jdbcTemplate,
            AuditService auditService,
            @Value("${medilink.booking.lock-minutes:5}") int bookingLockMinutes,
            @Value("${medilink.booking.waitlist-offer-minutes:10}") int waitlistOfferMinutes) {
        this.clinicRepository = clinicRepository;
        this.doctorRepository = doctorRepository;
        this.membershipRepository = membershipRepository;
        this.scheduleRepository = scheduleRepository;
        this.exceptionRepository = exceptionRepository;
        this.medicalActRepository = medicalActRepository;
        this.appointmentRepository = appointmentRepository;
        this.waitlistRepository = waitlistRepository;
        this.userRepository = userRepository;
        this.dependentRepository = dependentRepository;
        this.paymentRepository = paymentRepository;
        this.teleSessionRepository = teleSessionRepository;
        this.notificationRepository = notificationRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.auditService = auditService;
        this.bookingLockMinutes = bookingLockMinutes;
        this.waitlistOfferMinutes = waitlistOfferMinutes;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listActiveClinics() {
        return clinicRepository.findByActiveTrueOrderByNameAsc().stream()
                .map(this::toClinicDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> searchDoctors(String specialty, UUID clinicId, String city, Boolean videoOnly) {
        List<DoctorProfile> doctors = doctorRepository.findAll();
        List<Map<String, Object>> result = new ArrayList<>();
        for (DoctorProfile doc : doctors) {
            if (specialty != null && !specialty.isBlank()
                    && !doc.getSpecialtyCode().equalsIgnoreCase(specialty.trim())
                    && !doc.getSpecialtyName().toLowerCase().contains(specialty.trim().toLowerCase())) {
                continue;
            }
            if (Boolean.TRUE.equals(videoOnly) && !doc.isTeleconsultationEnabled()) {
                continue;
            }
            List<Clinic> docClinics = membershipRepository.findByUserIdAndActiveTrue(doc.getUser().getId())
                    .stream()
                    .map(ClinicMembership::getClinic)
                    .filter(Clinic::isActive)
                    .distinct()
                    .toList();

            if (clinicId != null && docClinics.stream().noneMatch(c -> c.getId().equals(clinicId))) {
                continue;
            }
            if (city != null && !city.isBlank()
                    && docClinics.stream().noneMatch(c -> c.getCity().equalsIgnoreCase(city.trim()))) {
                continue;
            }
            result.add(toDoctorDto(doc, docClinics));
        }
        return result;
    }

    @Transactional
    public List<Map<String, Object>> getDoctorDailySlots(UUID doctorId, LocalDate date, UUID clinicFilter, AppointmentMode modeFilter) {
        expireStaleLocksInline();

        DoctorProfile doc = doctorRepository.findById(doctorId)
                .orElseThrow(() -> ApiException.notFound("Praticien introuvable."));

        int isoDay = date.getDayOfWeek().getValue();
        List<WorkingSchedule> schedules = scheduleRepository.findByDoctorIdAndDayOfWeekAndActiveTrue(doctorId, isoDay);
        LocalDateTime dayStart = date.atStartOfDay();
        LocalDateTime dayEnd = date.plusDays(1).atStartOfDay();

        List<ScheduleException> exceptions = exceptionRepository
                .findByDoctorIdAndEndDatetimeAfterAndStartDatetimeBefore(doctorId, dayStart, dayEnd);
        List<Appointment> existing = appointmentRepository
                .findByDoctorIdAndStartTimeBetweenOrderByStartTimeAsc(doctorId, dayStart, dayEnd);

        List<Map<String, Object>> slots = new ArrayList<>();
        for (WorkingSchedule ws : schedules) {
            if (clinicFilter != null && !ws.getClinic().getId().equals(clinicFilter)) {
                continue;
            }
            if (modeFilter != null && modeFilter != AppointmentMode.BOTH
                    && ws.getAllowedMode() != AppointmentMode.BOTH
                    && ws.getAllowedMode() != modeFilter) {
                continue;
            }

            int step = ws.getSlotDurationMinutes() > 0 ? ws.getSlotDurationMinutes() : 30;
            LocalTime cursor = ws.getStartTime();
            while (!cursor.plusMinutes(step).isAfter(ws.getEndTime())) {
                LocalDateTime slotStart = LocalDateTime.of(date, cursor);
                LocalDateTime slotEnd = slotStart.plusMinutes(step);

                boolean onLeave = exceptions.stream()
                        .anyMatch(ex -> ex.getStartDatetime().isBefore(slotEnd) && ex.getEndDatetime().isAfter(slotStart));

                Optional<Appointment> blocking = existing.stream()
                        .filter(a -> List.of(AppointmentStatus.LOCKED, AppointmentStatus.CONFIRMED, AppointmentStatus.IN_PROGRESS)
                                .contains(a.getStatus()))
                        .filter(a -> a.getStartTime().isBefore(slotEnd) && a.getEndTime().isAfter(slotStart))
                        .findFirst();

                boolean inPast = slotStart.isBefore(LocalDateTime.now(ZoneId.of(ws.getClinic().getTimezone())).minusMinutes(5));
                boolean available = !onLeave && blocking.isEmpty() && !inPast;
                String statusLabel = "Disponible";
                if (onLeave) statusLabel = "Congé / Indisponible";
                else if (blocking.isPresent()) {
                    statusLabel = blocking.get().getStatus() == AppointmentStatus.LOCKED
                            ? "Verrouillé (paiement en cours)"
                            : "Déjà réservé";
                } else if (inPast) {
                    statusLabel = "Passé";
                }

                BigDecimal fee = (modeFilter == AppointmentMode.VIDEO || ws.getAllowedMode() == AppointmentMode.VIDEO)
                        ? doc.getTeleconsultationFeeMad()
                        : doc.getConsultationFeeMad();

                Map<String, Object> slot = new LinkedHashMap<>();
                slot.put("startTime", slotStart.toString());
                slot.put("endTime", slotEnd.toString());
                slot.put("clinicId", ws.getClinic().getId());
                slot.put("clinicName", ws.getClinic().getName());
                slot.put("clinicCity", ws.getClinic().getCity());
                slot.put("doctorId", doc.getId());
                slot.put("doctorName", "Dr " + doc.getUser().getFullName());
                slot.put("allowedMode", ws.getAllowedMode().name());
                slot.put("available", available);
                slot.put("statusLabel", statusLabel);
                slot.put("feeMad", fee);
                slots.add(slot);

                cursor = cursor.plusMinutes(step);
            }
        }
        return slots;
    }

    @Transactional
    public Map<String, Object> bookAppointment(AuthenticatedUser actor, BookAppointmentRequest req, String ipAddress) {
        if (req.mode() == AppointmentMode.BOTH) {
            throw ApiException.badRequest("INVALID_MODE", "Veuillez choisir Présentiel ou Téléconsultation vidéo.");
        }

        // Verrou transactionnel PostgreSQL par medecin (evite les courses critiques avant meme l'insertion GiST)
        long lockKey = req.doctorId().getMostSignificantBits() ^ req.doctorId().getLeastSignificantBits();
        jdbcTemplate.queryForObject("SELECT pg_advisory_xact_lock(?)", Object.class, lockKey);

        expireStaleLocksInline();

        DoctorProfile doctor = doctorRepository.findById(req.doctorId())
                .orElseThrow(() -> ApiException.notFound("Praticien introuvable."));
        Clinic clinic = clinicRepository.findById(req.clinicId())
                .orElseThrow(() -> ApiException.notFound("Établissement introuvable."));

        UUID targetPatientId = req.patientUserId() != null ? req.patientUserId() : actor.userId();
        if (actor.primaryRole() == SystemRole.PATIENT && !targetPatientId.equals(actor.userId())) {
            throw ApiException.forbidden("Un patient ne peut réserver que pour son compte ou ses proches mineurs.");
        }
        UserAccount patient = userRepository.findById(targetPatientId)
                .orElseThrow(() -> ApiException.notFound("Patient introuvable."));

        DependentProfile dependent = null;
        if (req.dependentId() != null) {
            dependent = dependentRepository.findById(req.dependentId())
                    .orElseThrow(() -> ApiException.notFound("Proche mineur introuvable."));
            boolean authorizedGuardian = dependent.getGuardian().getId().equals(patient.getId())
                    || (dependent.isDelegationActive() && patient.getEmail().equalsIgnoreCase(dependent.getDelegatedToEmail()));
            if (!authorizedGuardian) {
                throw ApiException.forbidden("Délégation inactive ou représentant non autorisé pour ce mineur.");
            }
        }

        int baseDuration = req.customDurationMinutes() != null && req.customDurationMinutes() >= 15
                ? req.customDurationMinutes() : 30;
        BigDecimal fee = req.mode() == AppointmentMode.VIDEO
                ? doctor.getTeleconsultationFeeMad()
                : doctor.getConsultationFeeMad();

        MedicalAct act = null;
        if (req.medicalActId() != null) {
            act = medicalActRepository.findById(req.medicalActId())
                    .orElseThrow(() -> ApiException.notFound("Acte médical introuvable."));
            baseDuration = act.getDurationMinutes();
            fee = act.getPriceMad();
        }

        if (req.additionalDurationMinutes() != null && req.additionalDurationMinutes() > 0) {
            baseDuration += req.additionalDurationMinutes();
        }

        int occurrences = (req.recurringWeeks() != null && req.recurringWeeks() > 1)
                ? Math.min(req.recurringWeeks(), 12) : 1;
        UUID seriesId = occurrences > 1 ? UUID.randomUUID() : null;

        boolean deskImmediateConfirm = Boolean.TRUE.equals(req.confirmImmediatelyAtDesk())
                && (actor.primaryRole() == SystemRole.SECRETARY
                || actor.primaryRole() == SystemRole.DOCTOR
                || actor.primaryRole() == SystemRole.CLINIC_ADMIN);

        List<Appointment> created = new ArrayList<>();
        for (int i = 0; i < occurrences; i++) {
            LocalDateTime start = req.startTime().plusWeeks(i);
            LocalDateTime end = start.plusMinutes(baseDuration);

            List<Appointment> overlaps = appointmentRepository.findOverlappingActiveAppointments(
                    doctor.getId(), start, end, null);
            if (!overlaps.isEmpty()) {
                throw ApiException.conflict("SLOT_ALREADY_TAKEN",
                        "Ce créneau (" + start + ") n'est plus disponible ou chevauche un autre rendez-vous du médecin dans le réseau.");
            }

            Appointment appt = new Appointment();
            appt.setDoctor(doctor);
            appt.setClinic(clinic);
            appt.setPatient(patient);
            appt.setDependent(dependent);
            appt.setMedicalAct(act);
            appt.setAdditionalActLabel(req.additionalActLabel());
            appt.setStartTime(start);
            appt.setEndTime(end);
            appt.setTimezoneId(clinic.getTimezone());
            appt.setMode(req.mode());
            if (deskImmediateConfirm) {
                appt.setStatus(AppointmentStatus.CONFIRMED);
                appt.setLockExpiresAt(null);
            } else {
                appt.setStatus(AppointmentStatus.LOCKED);
                appt.setLockExpiresAt(Instant.now().plus(bookingLockMinutes, ChronoUnit.MINUTES));
            }
            appt.setFeeMad(fee);
            appt.setInsuranceDeclared(req.insuranceDeclared());
            appt.setAttendanceConfirmToken(UUID.randomUUID().toString().replace("-", ""));
            appt.setRecurringSeriesId(seriesId);
            appt.setReason(req.reason());
            appt.setCreatedBy(userRepository.findById(actor.userId()).orElse(patient));

            try {
                appointmentRepository.saveAndFlush(appt);
            } catch (DataIntegrityViolationException ex) {
                throw ApiException.conflict("SLOT_ALREADY_TAKEN",
                        "Créneau déjà attribué simultanément à un autre patient.");
            }

            if (appt.getMode() == AppointmentMode.VIDEO) {
                TeleconsultationSession session = new TeleconsultationSession();
                session.setAppointment(appt);
                session.setRoomCode("ML-" + appt.getId().toString().substring(0, 8).toUpperCase());
                teleSessionRepository.save(session);
            }
            created.add(appt);
        }

        Appointment primary = created.get(0);
        auditService.recordWithinCurrentTx(actor, clinic.getId(), patient.getId(),
                deskImmediateConfirm ? "APPOINTMENT_CREATED_CONFIRMED" : "APPOINTMENT_LOCKED_5MIN",
                "APPOINTMENT", primary.getId().toString(), ipAddress,
                "Réservation Dr " + doctor.getUser().getLastName() + " (" + clinic.getCode() + ") le " + primary.getStartTime(),
                false);

        return toAppointmentDto(primary);
    }

    @Transactional
    public Map<String, Object> rescheduleAppointment(AuthenticatedUser actor, UUID appointmentId, RescheduleRequest req, String ipAddress) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Rendez-vous introuvable."));

        assertCanModifyAppointment(actor, appt);
        if (!req.newEndTime().isAfter(req.newStartTime())) {
            throw ApiException.badRequest("INVALID_TIME_RANGE", "L'heure de fin doit être postérieure à l'heure de début.");
        }

        long lockKey = appt.getDoctor().getId().getMostSignificantBits() ^ appt.getDoctor().getId().getLeastSignificantBits();
        jdbcTemplate.queryForObject("SELECT pg_advisory_xact_lock(?)", Object.class, lockKey);

        List<Appointment> overlaps = appointmentRepository.findOverlappingActiveAppointments(
                appt.getDoctor().getId(), req.newStartTime(), req.newEndTime(), appt.getId());
        if (!overlaps.isEmpty()) {
            throw ApiException.conflict("CONFLICT_DETECTED",
                    "Conflit d'agenda détecté : Dr " + appt.getDoctor().getUser().getFullName()
                            + " a déjà un rendez-vous sur cette plage (" + overlaps.get(0).getClinic().getName() + ").");
        }

        LocalDateTime oldStart = appt.getStartTime();
        LocalDateTime oldEnd = appt.getEndTime();
        Clinic oldClinic = appt.getClinic();
        Clinic targetClinic = oldClinic;
        if (req.clinicId() != null) {
            targetClinic = clinicRepository.findById(req.clinicId())
                    .orElseThrow(() -> ApiException.notFound("Établissement introuvable."));
            appt.setClinic(targetClinic);
            appt.setTimezoneId(targetClinic.getTimezone());
        }
        appt.setStartTime(req.newStartTime());
        appt.setEndTime(req.newEndTime());
        // Report : incrementer la version, invalider l'ancien lien de confirmation et reinitialiser la presence
        appt.setScheduleVersion(appt.getScheduleVersion() + 1);
        appt.setPatientConfirmedAttendance(false);
        appt.setAttendanceConfirmToken(UUID.randomUUID().toString().replace("-", ""));
        appt.setUpdatedAt(Instant.now());
        appointmentRepository.saveAndFlush(appt);

        // B4/B5 : la place liberee revient a la liste d'attente de l'ANCIENNE clinique
        offerFreedSlotToWaitlist(appt.getDoctor(), oldClinic, oldStart, oldEnd);

        auditService.record(actor, appt.getClinic().getId(), appt.getPatient().getId(),
                "APPOINTMENT_RESCHEDULED", "APPOINTMENT", appt.getId().toString(), ipAddress,
                "Déplacement de " + oldStart + " (" + oldClinic.getCode() + ") vers "
                        + req.newStartTime() + " (" + targetClinic.getCode() + ", v" + appt.getScheduleVersion() + ")", false);

        return toAppointmentDto(appt);
    }

    @Transactional
    public Map<String, Object> cancelAppointment(AuthenticatedUser actor, UUID appointmentId, CancelRequest req, String ipAddress) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Rendez-vous introuvable."));

        assertCanModifyAppointment(actor, appt);
        if (appt.getStatus() == AppointmentStatus.CANCELLED || appt.getStatus() == AppointmentStatus.COMPLETED) {
            throw ApiException.badRequest("CANNOT_CANCEL", "Ce rendez-vous ne peut plus être annulé.");
        }

        ZoneId zone = ZoneId.of(appt.getTimezoneId());
        ZonedDateTime nowZoned = ZonedDateTime.now(zone);
        ZonedDateTime startZoned = appt.getStartTime().atZone(zone);
        long hoursBefore = Duration.between(nowZoned, startZoned).toHours();

        BigDecimal feeApplied = BigDecimal.ZERO;
        if (actor.primaryRole() == SystemRole.PATIENT
                && appt.getStatus() == AppointmentStatus.CONFIRMED
                && hoursBefore < appt.getClinic().getCancellationCutoffHours()) {
            feeApplied = appt.getClinic().getLateCancellationFeeMad();
        }

        appt.setStatus(AppointmentStatus.CANCELLED);
        appt.setCancellationFeeMad(feeApplied);
        appt.setCancellationReason(req != null ? req.reason() : null);
        appt.setUpdatedAt(Instant.now());
        appointmentRepository.saveAndFlush(appt);

        offerFreedSlotToWaitlist(appt.getDoctor(), appt.getClinic(), appt.getStartTime(), appt.getEndTime());

        auditService.record(actor, appt.getClinic().getId(), appt.getPatient().getId(),
                "APPOINTMENT_CANCELLED", "APPOINTMENT", appt.getId().toString(), ipAddress,
                "Annulation RDV (frais tardifs MAD : " + feeApplied + ")", false);

        return toAppointmentDto(appt);
    }

    @Transactional
    public Map<String, Object> confirmAttendanceOneClick(String token) {
        Appointment appt = appointmentRepository.findByAttendanceConfirmToken(token)
                .orElseThrow(() -> ApiException.notFound("Jeton de confirmation invalide ou remplacé."));
        if (appt.getStatus() == AppointmentStatus.CANCELLED
                || appt.getStatus() == AppointmentStatus.EXPIRED
                || appt.getStatus() == AppointmentStatus.COMPLETED) {
            throw ApiException.conflict("APPOINTMENT_NOT_CONFIRMABLE",
                    "Ce rendez-vous est annulé, expiré ou déjà terminé.");
        }
        LocalDateTime nowInClinic = LocalDateTime.now(ZoneId.of(appt.getTimezoneId()));
        if (nowInClinic.isAfter(appt.getEndTime())) {
            throw ApiException.conflict("APPOINTMENT_PAST",
                    "Impossible de confirmer un rendez-vous déjà passé.");
        }
        boolean already = appt.isPatientConfirmedAttendance();
        if (!already) {
            appt.setPatientConfirmedAttendance(true);
            appt.setUpdatedAt(Instant.now());
            appointmentRepository.save(appt);
        }
        return Map.of(
                "confirmed", true,
                "alreadyConfirmed", already,
                "appointmentId", appt.getId(),
                "startTime", appt.getStartTime().toString(),
                "timezoneId", appt.getTimezoneId()
        );
    }

    @Transactional
    public Map<String, Object> updateAppointmentOperationalStatus(
            AuthenticatedUser actor, UUID appointmentId, AppointmentStatus nextStatus, String ipAddress) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Rendez-vous introuvable."));
        if (actor.primaryRole() == SystemRole.PATIENT) {
            throw ApiException.forbidden("Modification de statut réservée à l'équipe de la clinique.");
        }
        if (!actor.hasAccessToClinic(appt.getClinic().getId())) {
            throw ApiException.forbidden("Ce rendez-vous relève d'un autre établissement.");
        }
        appt.setStatus(nextStatus);
        appt.setLockExpiresAt(null);
        appt.setUpdatedAt(Instant.now());
        appointmentRepository.save(appt);
        auditService.record(actor, appt.getClinic().getId(), appt.getPatient().getId(),
                "APPOINTMENT_STATUS_" + nextStatus.name(), "APPOINTMENT", appt.getId().toString(), ipAddress,
                "Statut mis à jour vers " + nextStatus.name(), false);
        return toAppointmentDto(appt);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAppointmentsForCalendar(
            AuthenticatedUser actor, LocalDateTime from, LocalDateTime to, UUID clinicId, UUID doctorId) {
        List<Appointment> list;
        if (actor.primaryRole() == SystemRole.PATIENT) {
            list = appointmentRepository.findByPatientIdOrderByStartTimeDesc(actor.userId());
        } else if (actor.primaryRole() == SystemRole.DOCTOR) {
            DoctorProfile doc = doctorRepository.findByUserId(actor.userId())
                    .orElseThrow(() -> ApiException.forbidden("Profil médecin introuvable."));
            list = appointmentRepository.findByDoctorIdAndStartTimeBetweenOrderByStartTimeAsc(doc.getId(), from, to);
            if (clinicId != null) {
                list = list.stream().filter(a -> a.getClinic().getId().equals(clinicId)).toList();
            }
        } else if (actor.primaryRole() == SystemRole.SUPER_ADMIN) {
            if (clinicId != null) {
                list = appointmentRepository.findByClinicIdAndStartTimeBetweenOrderByStartTimeAsc(clinicId, from, to);
            } else {
                list = appointmentRepository.findByStartTimeBetweenOrderByStartTimeAsc(from, to);
            }
        } else {
            // SECRETARY or CLINIC_ADMIN : strict isolation to authorized clinics
            UUID targetClinic = clinicId != null ? clinicId
                    : actor.authorizedClinicIds().stream().findFirst().orElse(null);
            if (targetClinic == null || !actor.hasAccessToClinic(targetClinic)) {
                throw ApiException.forbidden("Accès refusé à l'agenda de cet établissement.");
            }
            list = appointmentRepository.findByClinicIdAndStartTimeBetweenOrderByStartTimeAsc(targetClinic, from, to);
        }

        if (doctorId != null) {
            list = list.stream().filter(a -> a.getDoctor().getId().equals(doctorId)).toList();
        }

        boolean hideClinicalReason = (actor.primaryRole() == SystemRole.SECRETARY
                || actor.primaryRole() == SystemRole.CLINIC_ADMIN
                || actor.primaryRole() == SystemRole.SUPER_ADMIN);

        return list.stream()
                .map(a -> toAppointmentDto(a, hideClinicalReason))
                .toList();
    }

    @Transactional
    public Map<String, Object> addWorkingSchedule(AuthenticatedUser actor, UUID doctorId, CreateScheduleRequest req, String ipAddress) {
        DoctorProfile doc = doctorRepository.findById(doctorId)
                .orElseThrow(() -> ApiException.notFound("Médecin introuvable."));
        if (actor.primaryRole() == SystemRole.DOCTOR && !doc.getUser().getId().equals(actor.userId())) {
            throw ApiException.forbidden("Vous ne pouvez modifier que vos propres plages horaires.");
        }
        if (actor.primaryRole() == SystemRole.CLINIC_ADMIN && !actor.hasAccessToClinic(req.clinicId())) {
            throw ApiException.forbidden("Établissement hors de votre périmètre.");
        }
        Clinic clinic = clinicRepository.findById(req.clinicId())
                .orElseThrow(() -> ApiException.notFound("Établissement introuvable."));

        WorkingSchedule ws = new WorkingSchedule();
        ws.setDoctor(doc);
        ws.setClinic(clinic);
        ws.setDayOfWeek(req.dayOfWeek());
        ws.setStartTime(req.startTime());
        ws.setEndTime(req.endTime());
        ws.setSlotDurationMinutes(req.slotDurationMinutes() >= 15 ? req.slotDurationMinutes() : 30);
        ws.setAllowedMode(req.allowedMode());
        scheduleRepository.save(ws);

        auditService.record(actor, clinic.getId(), null, "SCHEDULE_CREATED",
                "WORKING_SCHEDULE", ws.getId().toString(), ipAddress,
                "Plage J" + ws.getDayOfWeek() + " " + ws.getStartTime() + "-" + ws.getEndTime(), false);

        return Map.of("id", ws.getId(), "dayOfWeek", ws.getDayOfWeek(),
                "startTime", ws.getStartTime().toString(), "endTime", ws.getEndTime().toString(),
                "clinicName", clinic.getName());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listDoctorSchedules(UUID doctorId) {
        return scheduleRepository.findByDoctorIdAndActiveTrueOrderByDayOfWeekAscStartTimeAsc(doctorId)
                .stream()
                .map(ws -> Map.<String, Object>of(
                        "id", ws.getId(),
                        "clinicId", ws.getClinic().getId(),
                        "clinicName", ws.getClinic().getName(),
                        "dayOfWeek", ws.getDayOfWeek(),
                        "startTime", ws.getStartTime().toString(),
                        "endTime", ws.getEndTime().toString(),
                        "slotDurationMinutes", ws.getSlotDurationMinutes(),
                        "allowedMode", ws.getAllowedMode().name()
                )).toList();
    }

    @Transactional
    public Map<String, Object> addScheduleException(AuthenticatedUser actor, UUID doctorId, CreateExceptionRequest req) {
        DoctorProfile doc = doctorRepository.findById(doctorId)
                .orElseThrow(() -> ApiException.notFound("Médecin introuvable."));
        if (actor.primaryRole() == SystemRole.DOCTOR && !doc.getUser().getId().equals(actor.userId())) {
            throw ApiException.forbidden("Opération non autorisée.");
        }
        ScheduleException ex = new ScheduleException();
        ex.setDoctor(doc);
        if (req.clinicId() != null) {
            ex.setClinic(clinicRepository.findById(req.clinicId()).orElse(null));
        }
        ex.setStartDatetime(req.startDatetime());
        ex.setEndDatetime(req.endDatetime());
        ex.setReason(req.reason());
        ex.setExceptionType(req.exceptionType() != null ? req.exceptionType() : "LEAVE");
        exceptionRepository.save(ex);
        return Map.of("id", ex.getId(), "reason", ex.getReason());
    }

    @Transactional
    public Map<String, Object> joinWaitlist(AuthenticatedUser actor, JoinWaitlistRequest req) {
        UserAccount patient = userRepository.findById(actor.userId())
                .orElseThrow(() -> ApiException.notFound("Patient introuvable."));
        DoctorProfile doc = doctorRepository.findById(req.doctorId())
                .orElseThrow(() -> ApiException.notFound("Médecin introuvable."));
        Clinic clinic = clinicRepository.findById(req.clinicId())
                .orElseThrow(() -> ApiException.notFound("Établissement introuvable."));

        WaitlistEntry entry = new WaitlistEntry();
        entry.setPatient(patient);
        entry.setDoctor(doc);
        entry.setClinic(clinic);
        entry.setPreferredDate(req.preferredDate());
        entry.setMode(req.mode());
        entry.setNotes(req.notes());
        waitlistRepository.save(entry);

        return toWaitlistDto(entry);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listWaitlist(AuthenticatedUser actor, UUID clinicId) {
        List<WaitlistEntry> entries;
        if (actor.primaryRole() == SystemRole.PATIENT) {
            entries = waitlistRepository.findByPatientIdOrderByCreatedAtDesc(actor.userId());
        } else {
            UUID target = clinicId != null ? clinicId : actor.authorizedClinicIds().stream().findFirst().orElse(null);
            if (target == null || !actor.hasAccessToClinic(target)) {
                return List.of();
            }
            entries = waitlistRepository.findByClinicIdOrderByCreatedAtDesc(target);
        }
        return entries.stream().map(this::toWaitlistDto).toList();
    }

    @Transactional
    public Map<String, Object> acceptWaitlistOffer(AuthenticatedUser actor, UUID waitlistId, String ipAddress) {
        WaitlistEntry entry = waitlistRepository.findById(waitlistId)
                .orElseThrow(() -> ApiException.notFound("Entrée de liste d'attente introuvable."));
        if (!entry.getPatient().getId().equals(actor.userId())) {
            throw ApiException.forbidden("Cette offre de créneau est nominative.");
        }
        if (!"OFFERED".equals(entry.getStatus())
                || entry.getOfferExpiresAt() == null
                || entry.getOfferExpiresAt().isBefore(Instant.now())) {
            throw ApiException.conflict("OFFER_EXPIRED", "Le délai de 10 minutes pour accepter ce créneau a expiré.");
        }

        int duration = (int) Duration.between(entry.getOfferedStartTime(), entry.getOfferedEndTime()).toMinutes();
        BookAppointmentRequest bookReq = new BookAppointmentRequest(
                entry.getDoctor().getId(),
                entry.getClinic().getId(),
                actor.userId(),
                null,
                null,
                null,
                null,
                entry.getOfferedStartTime(),
                duration,
                entry.getMode() == AppointmentMode.BOTH ? AppointmentMode.VIDEO : entry.getMode(),
                "Créneau attribué via la liste d'attente prioritaire",
                null,
                1,
                false
        );
        Map<String, Object> booked = bookAppointment(actor, bookReq, ipAddress);
        entry.setStatus("CONVERTED");
        waitlistRepository.save(entry);
        return booked;
    }

    @Scheduled(fixedDelay = 30_000)
    @Transactional
    public void cleanupExpiredLocksAndWaitlistOffers() {
        expireStaleLocksInline();

        List<WaitlistEntry> expiredOffers = waitlistRepository.findByStatusAndOfferExpiresAtBefore("OFFERED", Instant.now());
        for (WaitlistEntry expired : expiredOffers) {
            LocalDateTime start = expired.getOfferedStartTime();
            LocalDateTime end = expired.getOfferedEndTime();
            expired.setStatus("EXPIRED_OFFER");
            waitlistRepository.save(expired);
            if (start != null && end != null) {
                offerFreedSlotToWaitlist(expired.getDoctor(), expired.getClinic(), start, end);
            }
        }
    }

    public void expireStaleLocksInline() {
        List<Appointment> expiredLocks = appointmentRepository
                .findByStatusAndLockExpiresAtBefore(AppointmentStatus.LOCKED, Instant.now());
        for (Appointment appt : expiredLocks) {
            appt.setStatus(AppointmentStatus.EXPIRED);
            appt.setUpdatedAt(Instant.now());
            appointmentRepository.saveAndFlush(appt);
            offerFreedSlotToWaitlist(appt.getDoctor(), appt.getClinic(), appt.getStartTime(), appt.getEndTime());
        }
    }

    public ZonedDateTime resolveZonedStart(Appointment appointment) {
        return appointment.getStartTime().atZone(ZoneId.of(appointment.getTimezoneId()));
    }

    private void offerFreedSlotToWaitlist(DoctorProfile doctor, Clinic clinic, LocalDateTime start, LocalDateTime end) {
        if (start.isBefore(LocalDateTime.now())) return;
        List<WaitlistEntry> candidates = waitlistRepository
                .findByDoctorIdAndPreferredDateAndStatusOrderByPriorityScoreDescCreatedAtAsc(
                        doctor.getId(), start.toLocalDate(), "WAITING");
        if (candidates.isEmpty()) return;

        WaitlistEntry winner = candidates.get(0);
        winner.setStatus("OFFERED");
        winner.setOfferedStartTime(start);
        winner.setOfferedEndTime(end);
        winner.setOfferExpiresAt(Instant.now().plus(waitlistOfferMinutes, ChronoUnit.MINUTES));
        waitlistRepository.save(winner);

        Notification notif = new Notification();
        notif.setRecipient(winner.getPatient());
        notif.setClinic(clinic);
        notif.setChannel("WEB");
        notif.setCategory("WAITLIST_OFFER");
        notif.setTitle("Créneau libéré — Réservation prioritaire (10 min)");
        notif.setContent("Un créneau avec Dr " + doctor.getUser().getFullName() + " (" + clinic.getName()
                + ") le " + start + " vous est proposé pendant " + waitlistOfferMinutes + " minutes.");
        notif.setActionUrl("/patient");
        notificationRepository.save(notif);
    }

    private void assertCanModifyAppointment(AuthenticatedUser actor, Appointment appt) {
        if (actor.primaryRole() == SystemRole.PATIENT) {
            if (!appt.getPatient().getId().equals(actor.userId())) {
                throw ApiException.forbidden("Vous ne pouvez modifier que vos propres rendez-vous.");
            }
            return;
        }
        if (actor.primaryRole() == SystemRole.DOCTOR) {
            if (!appt.getDoctor().getUser().getId().equals(actor.userId())) {
                throw ApiException.forbidden("Vous ne pouvez gérer que vos propres rendez-vous.");
            }
            return;
        }
        if (!actor.hasAccessToClinic(appt.getClinic().getId())) {
            throw ApiException.forbidden("Ce rendez-vous appartient à un autre établissement.");
        }
    }

    public Map<String, Object> toClinicDto(Clinic c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("code", c.getCode());
        m.put("name", c.getName());
        m.put("city", c.getCity());
        m.put("address", c.getAddress());
        m.put("phone", c.getPhone());
        m.put("email", c.getEmail());
        m.put("timezone", c.getTimezone());
        m.put("cancellationCutoffHours", c.getCancellationCutoffHours());
        m.put("lateCancellationFeeMad", c.getLateCancellationFeeMad());
        m.put("active", c.isActive());
        return m;
    }

    public Map<String, Object> toDoctorDto(DoctorProfile doc, List<Clinic> clinics) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", doc.getId());
        m.put("userId", doc.getUser().getId());
        m.put("fullName", "Dr " + doc.getUser().getFullName());
        m.put("licenseNumber", doc.getLicenseNumber());
        m.put("specialtyCode", doc.getSpecialtyCode());
        m.put("specialtyName", doc.getSpecialtyName());
        m.put("biography", doc.getBiography());
        m.put("consultationFeeMad", doc.getConsultationFeeMad());
        m.put("teleconsultationFeeMad", doc.getTeleconsultationFeeMad());
        m.put("teleconsultationEnabled", doc.isTeleconsultationEnabled());
        m.put("acceptingNewPatients", doc.isAcceptingNewPatients());
        m.put("clinics", clinics.stream().map(this::toClinicDto).toList());
        return m;
    }

    public Map<String, Object> toAppointmentDto(Appointment a) {
        return toAppointmentDto(a, false);
    }

    public Map<String, Object> toAppointmentDto(Appointment a, boolean hideClinicalReason) {
        List<PaymentTransaction> txs = paymentRepository.findByAppointmentIdOrderByCreatedAtDesc(a.getId());
        Optional<PaymentTransaction> paidTx = txs.stream()
                .filter(t -> t.getStatus() == PaymentStatus.PAID || t.getStatus() == PaymentStatus.PARTIALLY_REFUNDED)
                .findFirst();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.getId());
        m.put("doctorId", a.getDoctor().getId());
        m.put("doctorName", "Dr " + a.getDoctor().getUser().getFullName());
        m.put("doctorSpecialty", a.getDoctor().getSpecialtyName());
        m.put("clinicId", a.getClinic().getId());
        m.put("clinicCode", a.getClinic().getCode());
        m.put("clinicName", a.getClinic().getName());
        m.put("clinicCity", a.getClinic().getCity());
        m.put("patientUserId", a.getPatient().getId());
        m.put("patientName", a.getPatient().getFullName());
        m.put("dependentId", a.getDependent() != null ? a.getDependent().getId() : null);
        m.put("dependentName", a.getDependent() != null ? a.getDependent().getFullName() : null);
        m.put("startTime", a.getStartTime().toString());
        m.put("endTime", a.getEndTime().toString());
        m.put("durationMinutes", Duration.between(a.getStartTime(), a.getEndTime()).toMinutes());
        m.put("mode", a.getMode().name());
        m.put("status", a.getStatus().name());
        m.put("lockExpiresAt", a.getLockExpiresAt() != null ? a.getLockExpiresAt().toString() : null);
        m.put("feeMad", a.getFeeMad());
        BigDecimal netMad = a.getFeeMad();
        if (a.getInsuranceDeclared() != null && !a.getInsuranceDeclared().isBlank()
                && a.getMedicalAct() != null
                && a.getMedicalAct().getInsuranceConventionRate().signum() > 0) {
            BigDecimal rate = a.getMedicalAct().getInsuranceConventionRate();
            BigDecimal discount = a.getFeeMad().multiply(rate).divide(new BigDecimal("100"), 2, java.math.RoundingMode.HALF_UP);
            netMad = a.getFeeMad().subtract(discount).max(BigDecimal.ZERO);
        }
        m.put("netPayableMad", netMad);
        m.put("discountAmountMad", a.getFeeMad().subtract(netMad).max(BigDecimal.ZERO));
        m.put("timezoneId", a.getTimezoneId());
        m.put("scheduleVersion", a.getScheduleVersion());
        m.put("cancellationFeeMad", a.getCancellationFeeMad());
        m.put("insuranceDeclared", a.getInsuranceDeclared());
        m.put("patientConfirmedAttendance", a.isPatientConfirmedAttendance());
        m.put("reason", hideClinicalReason ? null : a.getReason());
        m.put("paymentStatus", paidTx.map(t -> t.getStatus().name())
                .orElse(txs.isEmpty() ? "UNPAID" : txs.get(0).getStatus().name()));
        m.put("invoiceNumber", paidTx.map(PaymentTransaction::getInvoiceNumber).orElse(null));
        teleSessionRepository.findByAppointmentId(a.getId())
                .ifPresentOrElse(s -> m.put("teleconsultationRoomCode", s.getRoomCode()),
                        () -> m.put("teleconsultationRoomCode", null));
        return m;
    }

    private Map<String, Object> toWaitlistDto(WaitlistEntry w) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", w.getId());
        m.put("patientName", w.getPatient().getFullName());
        m.put("doctorId", w.getDoctor().getId());
        m.put("doctorName", "Dr " + w.getDoctor().getUser().getFullName());
        m.put("clinicId", w.getClinic().getId());
        m.put("clinicName", w.getClinic().getName());
        m.put("preferredDate", w.getPreferredDate().toString());
        m.put("mode", w.getMode().name());
        m.put("status", w.getStatus());
        m.put("offeredStartTime", w.getOfferedStartTime() != null ? w.getOfferedStartTime().toString() : null);
        m.put("offeredEndTime", w.getOfferedEndTime() != null ? w.getOfferedEndTime().toString() : null);
        m.put("offerExpiresAt", w.getOfferExpiresAt() != null ? w.getOfferExpiresAt().toString() : null);
        m.put("notes", w.getNotes());
        return m;
    }
}
