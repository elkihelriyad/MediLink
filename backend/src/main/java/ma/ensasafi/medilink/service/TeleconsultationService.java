package ma.ensasafi.medilink.service;

import jakarta.validation.constraints.NotBlank;
import ma.ensasafi.medilink.audit.AuditService;
import ma.ensasafi.medilink.common.ApiException;
import ma.ensasafi.medilink.common.CryptoService;
import ma.ensasafi.medilink.domain.entity.*;
import ma.ensasafi.medilink.domain.enums.AppointmentMode;
import ma.ensasafi.medilink.domain.enums.AppointmentStatus;
import ma.ensasafi.medilink.domain.enums.SystemRole;
import ma.ensasafi.medilink.domain.enums.TeleconsultationStatus;
import ma.ensasafi.medilink.domain.repository.*;
import ma.ensasafi.medilink.security.AuthenticatedUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
public class TeleconsultationService {

    public record SendChatRequest(@NotBlank String content, UUID attachedDocumentId) {}
    public record GuestInviteRequest(@NotBlank String guestLabel) {}
    public record IncidentReportRequest(@NotBlank String incidentNotes, boolean audioOnlyFallbackUsed) {}

    private final TeleconsultationSessionRepository sessionRepository;
    private final ConsultationMessageRepository messageRepository;
    private final AppointmentRepository appointmentRepository;
    private final DoctorProfileRepository doctorRepository;
    private final AuditService auditService;

    public TeleconsultationService(
            TeleconsultationSessionRepository sessionRepository,
            ConsultationMessageRepository messageRepository,
            AppointmentRepository appointmentRepository,
            DoctorProfileRepository doctorRepository,
            AuditService auditService) {
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.appointmentRepository = appointmentRepository;
        this.doctorRepository = doctorRepository;
        this.auditService = auditService;
    }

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

        if (actor.primaryRole() == SystemRole.PATIENT && session.getStatus() == TeleconsultationStatus.READY) {
            session.setStatus(TeleconsultationStatus.PATIENT_WAITING);
            if (session.getPatientWaitingSince() == null) {
                session.setPatientWaitingSince(Instant.now());
            }
            sessionRepository.save(session);
        }

        auditService.record(actor, appt.getClinic().getId(), appt.getPatient().getId(),
                "TELECONSULTATION_ENTERED", "TELECONSULTATION", session.getId().toString(), ipAddress,
                "Entrée dans l'espace de téléconsultation " + session.getRoomCode(), false);

        return toSessionDto(session, actor);
    }

    @Transactional
    public Map<String, Object> admitAndStartCall(AuthenticatedUser actor, UUID appointmentId, String ipAddress) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Rendez-vous introuvable."));
        if (actor.primaryRole() != SystemRole.DOCTOR || !appt.getDoctor().getUser().getId().equals(actor.userId())) {
            throw ApiException.forbidden("Seul le médecin titulaire de la consultation peut ouvrir la salle vidéo.");
        }

        TeleconsultationSession session = sessionRepository.findByAppointmentId(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Session de téléconsultation introuvable."));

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
        sessionRepository.save(session);

        if (actor.primaryRole() == SystemRole.DOCTOR) {
            appt.setStatus(AppointmentStatus.COMPLETED);
            appt.setUpdatedAt(now);
            appointmentRepository.save(appt);
        }

        auditService.record(actor, appt.getClinic().getId(), appt.getPatient().getId(),
                "TELECONSULTATION_ENDED", "TELECONSULTATION", session.getId().toString(), ipAddress,
                "Fin d'appel — durée mesurée : " + session.getDurationSeconds() + " s", false);

        return toSessionDto(session, actor);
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
        return waiting.stream().map(s -> {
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
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sessionId", s.getId());
        m.put("appointmentId", a.getId());
        m.put("roomCode", s.getRoomCode());
        m.put("status", s.getStatus().name());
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
}
