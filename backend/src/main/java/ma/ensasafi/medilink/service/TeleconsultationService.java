package ma.ensasafi.medilink.service;

import jakarta.validation.constraints.NotBlank;
import ma.ensasafi.medilink.audit.AuditService;
import ma.ensasafi.medilink.common.ApiException;
import ma.ensasafi.medilink.common.CryptoService;
import ma.ensasafi.medilink.domain.entity.*;
import ma.ensasafi.medilink.domain.enums.AppointmentMode;
import ma.ensasafi.medilink.domain.enums.AppointmentStatus;
import ma.ensasafi.medilink.domain.enums.PaymentStatus;
import ma.ensasafi.medilink.domain.enums.SystemRole;
import ma.ensasafi.medilink.domain.enums.TeleconsultationStatus;
import ma.ensasafi.medilink.domain.repository.*;
import ma.ensasafi.medilink.security.AuthenticatedUser;
import ma.ensasafi.medilink.web.TeleconsultationWebSocketHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

@Service
public class TeleconsultationService {

    public record SendChatRequest(@NotBlank String content, UUID attachedDocumentId) {}
    public record GuestInviteRequest(@NotBlank String guestLabel) {}
    public record IncidentReportRequest(@NotBlank String incidentNotes, boolean audioOnlyFallbackUsed) {}

    public record WindowState(String state, long secondsUntilOpen, long secondsUntilClose, boolean closingSoon) {}

    private final TeleconsultationSessionRepository sessionRepository;
    private final ConsultationMessageRepository messageRepository;
    private final AppointmentRepository appointmentRepository;
    private final PaymentTransactionRepository paymentRepository;
    private final DoctorProfileRepository doctorRepository;
    private final NotificationRepository notificationRepository;
    private final TeleconsultationWebSocketHandler wsHandler;
    private final AuditService auditService;
    private final String stunUrl;
    private final String turnUrl;
    private final String turnStaticSecret;
    private final String turnStaticUser;
    private final String turnStaticCredential;

    public TeleconsultationService(
            TeleconsultationSessionRepository sessionRepository,
            ConsultationMessageRepository messageRepository,
            AppointmentRepository appointmentRepository,
            PaymentTransactionRepository paymentRepository,
            DoctorProfileRepository doctorRepository,
            NotificationRepository notificationRepository,
            TeleconsultationWebSocketHandler wsHandler,
            AuditService auditService,
            @Value("${medilink.webrtc.stun-url:stun:localhost:3479}") String stunUrl,
            @Value("${medilink.webrtc.turn-url:turn:localhost:3479}") String turnUrl,
            @Value("${medilink.webrtc.turn-static-secret:}") String turnStaticSecret,
            @Value("${medilink.webrtc.turn-username:medilinkwebrtc}") String turnStaticUser,
            @Value("${medilink.webrtc.turn-credential:change_me_turn_demo_only}") String turnStaticCredential) {
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.appointmentRepository = appointmentRepository;
        this.paymentRepository = paymentRepository;
        this.doctorRepository = doctorRepository;
        this.notificationRepository = notificationRepository;
        this.wsHandler = wsHandler;
        this.auditService = auditService;
        this.stunUrl = stunUrl;
        this.turnUrl = turnUrl;
        this.turnStaticSecret = turnStaticSecret;
        this.turnStaticUser = turnStaticUser;
        this.turnStaticCredential = turnStaticCredential;
    }

    /**
     * Lecture seule de la session : n'inscrit JAMAIS le patient automatiquement dans la file d'attente (P0).
     */
    @Transactional
    public Map<String, Object> getOrInitSession(AuthenticatedUser actor, UUID appointmentId, String ipAddress) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Rendez-vous introuvable."));
        assertTeleconsultationParticipant(actor, appt);

        if (appt.getMode() != AppointmentMode.VIDEO) {
            throw ApiException.badRequest("NOT_VIDEO_APPOINTMENT", "Ce rendez-vous est prévu en présentiel.");
        }
        if (appt.getStatus() == AppointmentStatus.CANCELLED || appt.getStatus() == AppointmentStatus.EXPIRED) {
            throw ApiException.badRequest("APPOINTMENT_INACTIVE", "Ce rendez-vous a été annulé ou a expiré.");
        }

        TeleconsultationSession session = sessionRepository.findByAppointmentId(appointmentId)
                .orElseGet(() -> {
                    TeleconsultationSession s = new TeleconsultationSession();
                    s.setAppointment(appt);
                    s.setRoomCode("ML-" + appt.getId().toString().substring(0, 8).toUpperCase());
                    return sessionRepository.save(s);
                });

        return toSessionDto(session, actor);
    }

    /**
     * Inscription explicite du patient en salle d'attente virtuelle (P0 : fenêtre horaire + paiement vérifiés).
     */
    @Transactional
    public Map<String, Object> joinWaitingRoom(AuthenticatedUser actor, UUID appointmentId, String ipAddress) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Rendez-vous introuvable."));
        if (!appt.getPatient().getId().equals(actor.userId())) {
            throw ApiException.forbidden("Seul le patient du rendez-vous peut rejoindre la salle d'attente.");
        }
        if (appt.getMode() != AppointmentMode.VIDEO) {
            throw ApiException.badRequest("NOT_VIDEO_APPOINTMENT", "Ce rendez-vous est prévu en présentiel.");
        }
        assertAppointmentEligibleForCall(appt);

        WindowState win = evaluateAccessWindow(appt);
        if ("TOO_EARLY".equals(win.state())) {
            throw ApiException.conflict("CONSULTATION_NOT_OPEN_YET",
                    "Votre consultation ouvre à " + appt.getStartTime().toLocalTime() + " (heure de la clinique).");
        }
        if ("CLOSED".equals(win.state())) {
            throw ApiException.conflict("CONSULTATION_CLOSED",
                    "La fenêtre horaire de cette consultation est terminée.");
        }

        TeleconsultationSession session = sessionRepository.findByAppointmentId(appointmentId)
                .orElseGet(() -> {
                    TeleconsultationSession s = new TeleconsultationSession();
                    s.setAppointment(appt);
                    s.setRoomCode("ML-" + appt.getId().toString().substring(0, 8).toUpperCase());
                    return sessionRepository.save(s);
                });

        if (session.getStatus() == TeleconsultationStatus.ENDED) {
            throw ApiException.conflict("SESSION_ENDED", "Cette consultation a déjà été clôturée.");
        }

        if (session.getStatus() == TeleconsultationStatus.READY) {
            session.setStatus(TeleconsultationStatus.PATIENT_WAITING);
            if (session.getPatientWaitingSince() == null) {
                session.setPatientWaitingSince(Instant.now());
            }
            sessionRepository.save(session);

            Notification doctorNotif = new Notification();
            doctorNotif.setRecipient(appt.getDoctor().getUser());
            doctorNotif.setClinic(appt.getClinic());
            doctorNotif.setAppointment(appt);
            doctorNotif.setChannel("WEB");
            doctorNotif.setCategory("WAITING_ROOM");
            doctorNotif.setTitle("Patient en salle d'attente virtuelle");
            doctorNotif.setContent(appt.getPatient().getFullName() + " attend votre admission pour la téléconsultation " + session.getRoomCode() + ".");
            doctorNotif.setActionUrl("/medecin");
            notificationRepository.save(doctorNotif);

            wsHandler.notifyDoctorQueueUpdated(appt.getDoctor().getUser().getId(), "QUEUE_UPDATED", appointmentId);

            auditService.record(actor, appt.getClinic().getId(), appt.getPatient().getId(),
                    "TELECONSULTATION_ENTERED", "TELECONSULTATION", session.getId().toString(), ipAddress,
                    "Entrée explicite en salle d'attente " + session.getRoomCode(), false);
        }

        return toSessionDto(session, actor);
    }

    @Transactional
    public Map<String, Object> leaveWaitingRoom(AuthenticatedUser actor, UUID appointmentId) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Rendez-vous introuvable."));
        if (!appt.getPatient().getId().equals(actor.userId())) {
            throw ApiException.forbidden("Opération non autorisée.");
        }
        TeleconsultationSession session = sessionRepository.findByAppointmentId(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Session introuvable."));
        if (session.getStatus() == TeleconsultationStatus.PATIENT_WAITING) {
            session.setStatus(TeleconsultationStatus.READY);
            session.setPatientWaitingSince(null);
            sessionRepository.save(session);
            wsHandler.notifyDoctorQueueUpdated(appt.getDoctor().getUser().getId(), "QUEUE_UPDATED", appointmentId);
        }
        return toSessionDto(session, actor);
    }

    @Transactional
    public Map<String, Object> admitAndStartCall(AuthenticatedUser actor, UUID appointmentId, String ipAddress) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Rendez-vous introuvable."));
        if (actor.primaryRole() != SystemRole.DOCTOR || !appt.getDoctor().getUser().getId().equals(actor.userId())) {
            throw ApiException.forbidden("Seul le médecin titulaire de la consultation peut ouvrir la salle vidéo.");
        }
        assertAppointmentEligibleForCall(appt);

        WindowState win = evaluateAccessWindow(appt);
        if ("CLOSED".equals(win.state())) {
            throw ApiException.conflict("CONSULTATION_CLOSED", "La fenêtre horaire de cette consultation est dépassée.");
        }

        TeleconsultationSession session = sessionRepository.findByAppointmentId(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Session de téléconsultation introuvable."));

        if (session.getStatus() == TeleconsultationStatus.ENDED) {
            throw ApiException.conflict("SESSION_ENDED", "Cette consultation est déjà clôturée.");
        }

        Instant now = Instant.now();
        session.setDoctorJoinedAt(now);
        if (session.getStartedAt() == null) {
            session.setStartedAt(now);
        }
        session.setStatus(TeleconsultationStatus.LIVE);
        sessionRepository.save(session);

        appt.setStatus(AppointmentStatus.IN_PROGRESS);
        appt.setUpdatedAt(now);
        appointmentRepository.save(appt);

        wsHandler.notifyDoctorQueueUpdated(appt.getDoctor().getUser().getId(), "QUEUE_UPDATED", appointmentId);
        wsHandler.notifyPatientAdmitted(appointmentId);

        auditService.record(actor, appt.getClinic().getId(), appt.getPatient().getId(),
                "TELECONSULTATION_STARTED", "TELECONSULTATION", session.getId().toString(), ipAddress,
                "Ouverture effective de l'appel WebRTC (aucun enregistrement vidéo — C6)", false);

        return toSessionDto(session, actor);
    }

    @Transactional
    public Map<String, Object> endCall(AuthenticatedUser actor, UUID appointmentId, String ipAddress) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Rendez-vous introuvable."));
        assertTeleconsultationParticipant(actor, appt);

        TeleconsultationSession session = sessionRepository.findByAppointmentId(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Session introuvable."));

        Instant now = Instant.now();
        session.setEndedAt(now);
        if (session.getStartedAt() != null) {
            session.setDurationSeconds(Math.max(1L, Duration.between(session.getStartedAt(), now).getSeconds()));
        }
        session.setStatus(TeleconsultationStatus.ENDED);
        session.setGuestTokenHash(null);
        sessionRepository.save(session);

        if (actor.primaryRole() == SystemRole.DOCTOR) {
            appt.setStatus(AppointmentStatus.COMPLETED);
            appt.setUpdatedAt(now);
            appointmentRepository.save(appt);
        }

        wsHandler.notifyDoctorQueueUpdated(appt.getDoctor().getUser().getId(), "QUEUE_UPDATED", appointmentId);
        wsHandler.closeConsultationRoom(appointmentId, "La consultation a été clôturée.");

        auditService.record(actor, appt.getClinic().getId(), appt.getPatient().getId(),
                "TELECONSULTATION_ENDED", "TELECONSULTATION", session.getId().toString(), ipAddress,
                "Fin d'appel — durée mesurée depuis admission : " + session.getDurationSeconds() + " s", false);

        return toSessionDto(session, actor);
    }

    @Scheduled(fixedDelay = 30_000)
    @Transactional
    public void autoCloseExpiredTeleconsultations() {
        List<TeleconsultationSession> active = sessionRepository.findByStatus(TeleconsultationStatus.LIVE);
        for (TeleconsultationSession s : active) {
            Appointment a = s.getAppointment();
            if (LocalDateTime.now(ZoneId.of(a.getTimezoneId())).isAfter(a.getEndTime())) {
                Instant now = Instant.now();
                s.setEndedAt(now);
                if (s.getStartedAt() != null) {
                    s.setDurationSeconds(Math.max(1L, Duration.between(s.getStartedAt(), now).getSeconds()));
                }
                s.setStatus(TeleconsultationStatus.ENDED);
                s.setGuestTokenHash(null);
                sessionRepository.save(s);
                wsHandler.closeConsultationRoom(a.getId(), "La fenêtre horaire prévue est terminée.");
            }
        }
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listDoctorWaitingQueue(AuthenticatedUser actor) {
        if (actor.primaryRole() != SystemRole.DOCTOR) {
            return List.of();
        }
        DoctorProfile doc = doctorRepository.findByUserId(actor.userId())
                .orElseThrow(() -> ApiException.forbidden("Profil médecin introuvable."));
        List<TeleconsultationSession> waiting = sessionRepository
                .findByAppointmentDoctorIdAndStatus(doc.getId(), TeleconsultationStatus.PATIENT_WAITING);
        Instant now = Instant.now();
        return waiting.stream()
                .filter(s -> !"CLOSED".equals(evaluateAccessWindow(s.getAppointment()).state()))
                .map(s -> {
                    long waitSec = s.getPatientWaitingSince() != null
                            ? Duration.between(s.getPatientWaitingSince(), now).getSeconds() : 0;
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("sessionId", s.getId());
                    m.put("appointmentId", s.getAppointment().getId());
                    m.put("roomCode", s.getRoomCode());
                    m.put("patientName", s.getAppointment().getPatient().getFullName());
                    m.put("patientUserId", s.getAppointment().getPatient().getId());
                    m.put("clinicName", s.getAppointment().getClinic().getName());
                    m.put("waitingSince", s.getPatientWaitingSince());
                    m.put("waitingSeconds", waitSec);
                    return m;
                }).toList();
    }

    @Transactional
    public Map<String, Object> appendChatMessage(
            AuthenticatedUser actor, UUID appointmentId, SendChatRequest req) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Rendez-vous introuvable."));
        assertTeleconsultationParticipant(actor, appt);
        TeleconsultationSession session = sessionRepository.findByAppointmentId(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Session introuvable."));

        if (session.getStatus() == TeleconsultationStatus.ENDED
                || "CLOSED".equals(evaluateAccessWindow(appt).state())) {
            throw ApiException.conflict("SESSION_CLOSED", "La consultation est terminée : les nouveaux échanges sont désactivés.");
        }

        ConsultationMessage msg = new ConsultationMessage();
        msg.setSession(session);
        msg.setSenderUserId(actor.userId());
        msg.setSenderLabel(actor.primaryRole() == SystemRole.DOCTOR ? "Dr " + actor.fullName() : actor.fullName());
        msg.setSenderRole(actor.primaryRole().name());
        msg.setMessageType(req.attachedDocumentId() != null ? "DOCUMENT" : "TEXT");
        msg.setContent(req.content().trim());
        msg.setAttachedDocumentId(req.attachedDocumentId());
        messageRepository.save(msg);

        return toMessageDto(msg);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listChatMessages(AuthenticatedUser actor, UUID appointmentId) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Rendez-vous introuvable."));
        assertTeleconsultationParticipant(actor, appt);
        TeleconsultationSession session = sessionRepository.findByAppointmentId(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Session introuvable."));
        return messageRepository.findBySessionIdOrderBySentAtAsc(session.getId())
                .stream()
                .map(this::toMessageDto)
                .toList();
    }

    @Transactional
    public Map<String, Object> grantPatientConsentForGuest(AuthenticatedUser actor, UUID appointmentId, boolean consented) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Rendez-vous introuvable."));
        if (!appt.getPatient().getId().equals(actor.userId())) {
            throw ApiException.forbidden("Seul le patient peut autoriser la présence d'un tiers (C7).");
        }
        TeleconsultationSession session = sessionRepository.findByAppointmentId(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Session introuvable."));
        session.setGuestConsentedByPatient(consented);
        if (!consented) {
            session.setGuestTokenHash(null);
            session.setGuestTokenUsed(false);
        }
        sessionRepository.save(session);
        return Map.of("guestConsentedByPatient", session.isGuestConsentedByPatient());
    }

    @Transactional
    public Map<String, Object> generateOneTimeGuestLink(AuthenticatedUser actor, UUID appointmentId, GuestInviteRequest req) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Rendez-vous introuvable."));
        assertTeleconsultationParticipant(actor, appt);
        TeleconsultationSession session = sessionRepository.findByAppointmentId(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Session introuvable."));

        if (session.getStatus() != TeleconsultationStatus.LIVE) {
            throw ApiException.conflict("SESSION_NOT_LIVE", "L'invitation d'un tiers nécessite une consultation vidéo active.");
        }
        if (!session.isGuestConsentedByPatient()) {
            throw ApiException.badRequest("PATIENT_CONSENT_REQUIRED",
                    "Le consentement préalable du patient est obligatoire avant d'inviter un tiers (C7).");
        }
        String rawToken = UUID.randomUUID().toString().replace("-", "");
        session.setGuestTokenHash(CryptoService.sha256Hex(rawToken));
        session.setGuestLabel(req.guestLabel());
        session.setGuestTokenUsed(false);
        sessionRepository.save(session);

        return Map.of(
                "guestLabel", req.guestLabel(),
                "oneTimeToken", rawToken,
                "invitePath", "/teleconsultation/" + appointmentId + "?guestToken=" + rawToken
        );
    }

    @Transactional
    public Map<String, Object> recordIncidentOrAudioFallback(
            AuthenticatedUser actor, UUID appointmentId, IncidentReportRequest req) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Rendez-vous introuvable."));
        assertTeleconsultationParticipant(actor, appt);
        TeleconsultationSession session = sessionRepository.findByAppointmentId(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Session introuvable."));
        if (req.audioOnlyFallbackUsed()) {
            session.setAudioOnlyFallbackUsed(true);
        }
        session.setIncidentNotes(req.incidentNotes());
        sessionRepository.save(session);
        return Map.of("recorded", true, "audioOnlyFallbackUsed", session.isAudioOnlyFallbackUsed());
    }

    public List<Map<String, Object>> buildIceServersConfig(AuthenticatedUser actor) {
        List<Map<String, Object>> servers = new ArrayList<>();
        servers.add(Map.of("urls", stunUrl));
        if (turnUrl != null && !turnUrl.isBlank()) {
            if (turnStaticSecret != null && !turnStaticSecret.isBlank()) {
                long expiry = Instant.now().getEpochSecond() + 3600;
                String tempUser = expiry + ":" + actor.userId();
                String tempCred = hmacSha1Base64(turnStaticSecret, tempUser);
                servers.add(Map.of("urls", turnUrl, "username", tempUser, "credential", tempCred));
            } else {
                servers.add(Map.of("urls", turnUrl, "username", turnStaticUser, "credential", turnStaticCredential));
            }
        }
        return servers;
    }

    public WindowState evaluateAccessWindow(Appointment appt) {
        ZoneId zone = ZoneId.of(appt.getTimezoneId());
        ZonedDateTime now = ZonedDateTime.now(zone);
        ZonedDateTime start = appt.getStartTime().atZone(zone);
        ZonedDateTime end = appt.getEndTime().atZone(zone);

        if (appt.getStatus() == AppointmentStatus.CANCELLED
                || appt.getStatus() == AppointmentStatus.EXPIRED
                || appt.getStatus() == AppointmentStatus.COMPLETED
                || now.isAfter(end)) {
            return new WindowState("CLOSED", 0, 0, false);
        }
        if (now.isBefore(start)) {
            return new WindowState("TOO_EARLY", Math.max(1, Duration.between(now, start).getSeconds()),
                    Duration.between(now, end).getSeconds(), false);
        }
        long untilClose = Math.max(0, Duration.between(now, end).getSeconds());
        return new WindowState("OPEN", 0, untilClose, untilClose <= 300);
    }

    private void assertAppointmentEligibleForCall(Appointment appt) {
        if (appt.getStatus() == AppointmentStatus.CANCELLED || appt.getStatus() == AppointmentStatus.EXPIRED) {
            throw ApiException.conflict("APPOINTMENT_INACTIVE", "Ce rendez-vous a été annulé ou a expiré.");
        }
        boolean paid = paymentRepository.findByAppointmentIdOrderByCreatedAtDesc(appt.getId()).stream()
                .anyMatch(t -> t.getStatus() == PaymentStatus.PAID || t.getStatus() == PaymentStatus.PARTIALLY_REFUNDED);
        boolean confirmed = appt.getStatus() == AppointmentStatus.CONFIRMED || appt.getStatus() == AppointmentStatus.IN_PROGRESS;
        if (!confirmed && !paid) {
            throw ApiException.conflict("PAYMENT_REQUIRED",
                    "Le règlement de la consultation doit être confirmé avant d'entrer en salle d'attente.");
        }
    }

    public void assertTeleconsultationParticipant(AuthenticatedUser actor, Appointment appt) {
        if (actor == null) {
            throw ApiException.unauthorized("Authentification requise.");
        }
        boolean isPatient = appt.getPatient().getId().equals(actor.userId());
        boolean isDoctor = appt.getDoctor().getUser().getId().equals(actor.userId());
        if (!isPatient && !isDoctor) {
            throw ApiException.forbidden("Accès refusé : seuls le patient et le praticien du rendez-vous peuvent rejoindre cette téléconsultation.");
        }
    }

    private Map<String, Object> toSessionDto(TeleconsultationSession s, AuthenticatedUser actor) {
        Appointment a = s.getAppointment();
        boolean isDoctor = actor.primaryRole() == SystemRole.DOCTOR;
        WindowState win = evaluateAccessWindow(a);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sessionId", s.getId());
        m.put("appointmentId", a.getId());
        m.put("roomCode", s.getRoomCode());
        m.put("status", s.getStatus().name());
        m.put("windowState", win.state());
        m.put("secondsUntilOpen", win.secondsUntilOpen());
        m.put("secondsUntilClose", win.secondsUntilClose());
        m.put("closingSoon", win.closingSoon());
        m.put("timezoneId", a.getTimezoneId());
        m.put("doctorName", "Dr " + a.getDoctor().getUser().getFullName());
        m.put("doctorSpecialty", a.getDoctor().getSpecialtyName());
        m.put("patientUserId", a.getPatient().getId());
        m.put("patientName", a.getDependent() != null ? a.getDependent().getFullName() : a.getPatient().getFullName());
        m.put("clinicId", a.getClinic().getId());
        m.put("clinicName", a.getClinic().getName());
        m.put("scheduledStart", a.getStartTime().toString());
        m.put("scheduledEnd", a.getEndTime().toString());
        m.put("patientWaitingSince", s.getPatientWaitingSince());
        m.put("startedAt", s.getStartedAt());
        m.put("endedAt", s.getEndedAt());
        m.put("durationSeconds", s.getDurationSeconds());
        m.put("audioOnlyFallbackUsed", s.isAudioOnlyFallbackUsed());
        m.put("guestConsentedByPatient", s.isGuestConsentedByPatient());
        m.put("canViewClinicalTabs", isDoctor);
        m.put("iceServers", buildIceServersConfig(actor));
        return m;
    }

    private Map<String, Object> toMessageDto(ConsultationMessage msg) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", msg.getId());
        m.put("senderUserId", msg.getSenderUserId());
        m.put("senderLabel", msg.getSenderLabel());
        m.put("senderRole", msg.getSenderRole());
        m.put("messageType", msg.getMessageType());
        m.put("content", msg.getContent());
        m.put("attachedDocumentId", msg.getAttachedDocumentId());
        m.put("sentAt", msg.getSentAt().toString());
        return m;
    }

    private String hmacSha1Base64(String secret, String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
            return Base64.getEncoder().encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return "";
        }
    }
}
