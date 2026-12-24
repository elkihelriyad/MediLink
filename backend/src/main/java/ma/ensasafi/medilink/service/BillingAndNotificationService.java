package ma.ensasafi.medilink.service;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import ma.ensasafi.medilink.audit.AuditService;
import ma.ensasafi.medilink.common.ApiException;
import ma.ensasafi.medilink.domain.entity.*;
import ma.ensasafi.medilink.domain.enums.AppointmentStatus;
import ma.ensasafi.medilink.domain.enums.PaymentStatus;
import ma.ensasafi.medilink.domain.enums.SystemRole;
import ma.ensasafi.medilink.domain.repository.*;
import ma.ensasafi.medilink.security.AuthenticatedUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class BillingAndNotificationService {

    public record SimulatedCheckoutRequest(
            @NotNull UUID appointmentId,
            @NotBlank String idempotencyKey,
            @NotBlank String simulationScenario,
            String holderDisplayName,
            String maskedTestLast4,
            String forbiddenRawPanCheck
    ) {}

    public record RefundRequest(@NotNull BigDecimal refundAmountMad, @NotBlank String reason) {}

    public record UpsertTemplateRequest(
            UUID clinicId,
            @NotBlank String templateCode,
            @NotBlank String channel,
            @NotBlank String language,
            String subjectTemplate,
            @NotBlank String bodyTemplate
    ) {}

    private final PaymentTransactionRepository paymentRepository;
    private final AppointmentRepository appointmentRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationTemplateRepository templateRepository;
    private final ClinicRepository clinicRepository;
    private final PdfGeneratorService pdfGeneratorService;
    private final JdbcTemplate jdbcTemplate;
    private final AuditService auditService;

    public BillingAndNotificationService(
            PaymentTransactionRepository paymentRepository,
            AppointmentRepository appointmentRepository,
            NotificationRepository notificationRepository,
            NotificationTemplateRepository templateRepository,
            ClinicRepository clinicRepository,
            PdfGeneratorService pdfGeneratorService,
            JdbcTemplate jdbcTemplate,
            AuditService auditService) {
        this.paymentRepository = paymentRepository;
        this.appointmentRepository = appointmentRepository;
        this.notificationRepository = notificationRepository;
        this.templateRepository = templateRepository;
        this.clinicRepository = clinicRepository;
        this.pdfGeneratorService = pdfGeneratorService;
        this.jdbcTemplate = jdbcTemplate;
        this.auditService = auditService;
    }

    @Transactional
    public Map<String, Object> processSimulatedCheckout(
            AuthenticatedUser actor, SimulatedCheckoutRequest req, String ipAddress) {

        // Protection stricte : refus de toute donnee bancaire reelle (PAN >= 12 chiffres)
        if ((req.forbiddenRawPanCheck() != null && req.forbiddenRawPanCheck().replaceAll("\\D", "").length() >= 12)
                || (req.holderDisplayName() != null && req.holderDisplayName().replaceAll("\\D", "").length() >= 12)) {
            throw ApiException.badRequest("REAL_CARD_DATA_FORBIDDEN",
                    "Environnement de démonstration : ne saisissez aucun numéro de carte bancaire complet.");
        }

        // Idempotence stricte (Phase 8 / Section 19)
        Optional<PaymentTransaction> existing = paymentRepository.findByIdempotencyKey(req.idempotencyKey().trim());
        if (existing.isPresent()) {
            return toTransactionDto(existing.get());
        }

        Appointment appt = appointmentRepository.findById(req.appointmentId())
                .orElseThrow(() -> ApiException.notFound("Rendez-vous introuvable."));

        boolean isOwnerPatient = appt.getPatient().getId().equals(actor.userId());
        boolean isClinicStaff = (actor.primaryRole() == SystemRole.SECRETARY || actor.primaryRole() == SystemRole.CLINIC_ADMIN)
                && actor.hasAccessToClinic(appt.getClinic().getId());
        if (!isOwnerPatient && !isClinicStaff) {
            throw ApiException.forbidden("Vous n'êtes pas autorisé à régler ce rendez-vous.");
        }

        if (appt.getStatus() == AppointmentStatus.LOCKED
                && appt.getLockExpiresAt() != null
                && appt.getLockExpiresAt().isBefore(Instant.now())) {
            appt.setStatus(AppointmentStatus.EXPIRED);
            appointmentRepository.save(appt);
            throw ApiException.conflict("LOCK_EXPIRED",
                    "Le délai de réservation temporaire de 5 minutes a expiré. Veuillez sélectionner à nouveau un créneau.");
        }

        if (appt.getStatus() == AppointmentStatus.CANCELLED || appt.getStatus() == AppointmentStatus.EXPIRED) {
            throw ApiException.conflict("APPOINTMENT_NOT_PAYABLE", "Ce rendez-vous n'est plus éligible au paiement.");
        }

        // Calcul tarifaire avec convention / tiers payant declaratif (E2)
        BigDecimal payable = calculateNetPayableMad(appt);

        PaymentTransaction tx = new PaymentTransaction();
        tx.setAppointment(appt);
        tx.setPatient(appt.getPatient());
        tx.setClinic(appt.getClinic());
        tx.setAmountMad(payable);
        tx.setCurrency("MAD");
        tx.setPaymentMethod(isClinicStaff ? "DESK_SIMULATED" : "SIMULATED_CARD");
        tx.setSimulationScenario(req.simulationScenario().toUpperCase());
        tx.setCardLast4Masked(req.maskedTestLast4() != null && req.maskedTestLast4().matches("\\d{4}")
                ? req.maskedTestLast4() : "4242");
        tx.setIdempotencyKey(req.idempotencyKey().trim());

        if ("APPROVE".equalsIgnoreCase(req.simulationScenario())) {
            String invoiceNumber = nextSequentialInvoiceNumber(appt.getClinic());
            tx.setStatus(PaymentStatus.PAID);
            tx.setInvoiceNumber(invoiceNumber);
            tx.setPaidAt(Instant.now());

            appt.setStatus(AppointmentStatus.CONFIRMED);
            appt.setLockExpiresAt(null);
            appt.setUpdatedAt(Instant.now());
            appointmentRepository.save(appt);

            dispatchConfirmationNotifications(appt, invoiceNumber, payable);
        } else if ("INSUFFICIENT_FUNDS".equalsIgnoreCase(req.simulationScenario())) {
            tx.setStatus(PaymentStatus.FAILED);
            tx.setFailureReason("Simulation d'échec : provision insuffisante signalée par l'émetteur.");
        } else {
            tx.setStatus(PaymentStatus.FAILED);
            tx.setFailureReason("Simulation d'échec : délai réseau dépassé auprès du prestataire simulé.");
        }

        paymentRepository.saveAndFlush(tx);

        auditService.record(actor, appt.getClinic().getId(), appt.getPatient().getId(),
                "PAYMENT_" + tx.getStatus().name(), "PAYMENT", tx.getId().toString(), ipAddress,
                "Montant=" + payable + " MAD, facture=" + tx.getInvoiceNumber(), false);

        return toTransactionDto(tx);
    }

    @Transactional
    public Map<String, Object> refundTransaction(
            AuthenticatedUser actor, UUID transactionId, RefundRequest req, String ipAddress) {
        PaymentTransaction tx = paymentRepository.findById(transactionId)
                .orElseThrow(() -> ApiException.notFound("Transaction introuvable."));

        if (actor.primaryRole() != SystemRole.CLINIC_ADMIN
                && actor.primaryRole() != SystemRole.SUPER_ADMIN
                && actor.primaryRole() != SystemRole.SECRETARY) {
            throw ApiException.forbidden("Remboursement réservé au secrétariat ou à l'administration de la clinique.");
        }
        if (!actor.hasAccessToClinic(tx.getClinic().getId())) {
            throw ApiException.forbidden("Transaction hors de votre établissement.");
        }
        if (tx.getStatus() != PaymentStatus.PAID && tx.getStatus() != PaymentStatus.PARTIALLY_REFUNDED) {
            throw ApiException.badRequest("NOT_REFUNDABLE", "Seule une transaction payée peut être remboursée.");
        }

        BigDecimal remaining = tx.getAmountMad().subtract(tx.getRefundedAmountMad());
        if (req.refundAmountMad().signum() <= 0 || req.refundAmountMad().compareTo(remaining) > 0) {
            throw ApiException.badRequest("INVALID_REFUND_AMOUNT",
                    "Le montant du remboursement dépasse le solde remboursable (" + remaining + " MAD).");
        }

        BigDecimal newRefunded = tx.getRefundedAmountMad().add(req.refundAmountMad());
        tx.setRefundedAmountMad(newRefunded);
        tx.setStatus(newRefunded.compareTo(tx.getAmountMad()) == 0
                ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED);
        paymentRepository.save(tx);

        auditService.record(actor, tx.getClinic().getId(), tx.getPatient().getId(),
                "PAYMENT_REFUNDED", "PAYMENT", tx.getId().toString(), ipAddress,
                "Remboursement de " + req.refundAmountMad() + " MAD — Motif : " + req.reason(), false);

        return toTransactionDto(tx);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTransactions(AuthenticatedUser actor, UUID clinicId) {
        List<PaymentTransaction> list;
        if (actor.primaryRole() == SystemRole.PATIENT) {
            list = paymentRepository.findByPatientIdOrderByCreatedAtDesc(actor.userId());
        } else if (actor.primaryRole() == SystemRole.SUPER_ADMIN) {
            list = clinicId != null
                    ? paymentRepository.findByClinicIdOrderByCreatedAtDesc(clinicId)
                    : paymentRepository.findAll();
        } else {
            UUID target = clinicId != null ? clinicId : actor.authorizedClinicIds().stream().findFirst().orElse(null);
            if (target == null || !actor.hasAccessToClinic(target)) {
                throw ApiException.forbidden("Accès non autorisé aux transactions de cet établissement.");
            }
            list = paymentRepository.findByClinicIdOrderByCreatedAtDesc(target);
        }
        return list.stream().map(this::toTransactionDto).toList();
    }

    @Transactional(readOnly = true)
    public byte[] downloadInvoicePdf(AuthenticatedUser actor, UUID transactionId) {
        PaymentTransaction tx = paymentRepository.findById(transactionId)
                .orElseThrow(() -> ApiException.notFound("Transaction introuvable."));
        boolean allowed = tx.getPatient().getId().equals(actor.userId())
                || actor.hasAccessToClinic(tx.getClinic().getId());
        if (!allowed) {
            throw ApiException.forbidden("Vous n'êtes pas autorisé à télécharger cette facture.");
        }
        return pdfGeneratorService.generateInvoicePdf(tx);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMyNotifications(AuthenticatedUser actor) {
        return notificationRepository.findByRecipientIdOrderByCreatedAtDesc(actor.userId())
                .stream()
                .map(n -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", n.getId());
                    m.put("channel", n.getChannel());
                    m.put("category", n.getCategory());
                    m.put("title", n.getTitle());
                    m.put("content", n.getContent());
                    m.put("actionUrl", n.getActionUrl());
                    m.put("deliveryStatus", n.getDeliveryStatus());
                    m.put("readAt", n.getReadAt());
                    m.put("createdAt", n.getCreatedAt());
                    return m;
                }).toList();
    }

    @Transactional
    public void markNotificationRead(AuthenticatedUser actor, UUID notificationId) {
        Notification n = notificationRepository.findById(notificationId)
                .orElseThrow(() -> ApiException.notFound("Notification introuvable."));
        if (!n.getRecipient().getId().equals(actor.userId())) {
            throw ApiException.forbidden("Notification d'un autre utilisateur.");
        }
        n.setReadAt(Instant.now());
        notificationRepository.save(n);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTemplates(UUID clinicId) {
        return templateRepository.findByClinicIdOrClinicIsNullOrderByTemplateCodeAscLanguageAsc(clinicId)
                .stream()
                .map(t -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", t.getId());
                    m.put("clinicId", t.getClinic() != null ? t.getClinic().getId() : null);
                    m.put("clinicName", t.getClinic() != null ? t.getClinic().getName() : "Modèle réseau par défaut");
                    m.put("templateCode", t.getTemplateCode());
                    m.put("channel", t.getChannel());
                    m.put("language", t.getLanguage());
                    m.put("subjectTemplate", t.getSubjectTemplate());
                    m.put("bodyTemplate", t.getBodyTemplate());
                    return m;
                }).toList();
    }

    @Transactional
    public Map<String, Object> upsertTemplate(AuthenticatedUser actor, UpsertTemplateRequest req) {
        if (actor.primaryRole() != SystemRole.CLINIC_ADMIN && actor.primaryRole() != SystemRole.SUPER_ADMIN) {
            throw ApiException.forbidden("Édition des modèles réservée aux administrateurs.");
        }
        if (req.clinicId() != null && !actor.hasAccessToClinic(req.clinicId())) {
            throw ApiException.forbidden("Établissement hors de votre périmètre.");
        }
        NotificationTemplate tpl = (req.clinicId() != null
                ? templateRepository.findFirstByClinicIdAndTemplateCodeAndChannelAndLanguage(
                        req.clinicId(), req.templateCode(), req.channel(), req.language())
                : templateRepository.findFirstByClinicIsNullAndTemplateCodeAndChannelAndLanguage(
                        req.templateCode(), req.channel(), req.language()))
                .orElseGet(NotificationTemplate::new);

        if (req.clinicId() != null) {
            tpl.setClinic(clinicRepository.findById(req.clinicId())
                    .orElseThrow(() -> ApiException.notFound("Clinique introuvable.")));
        }
        tpl.setTemplateCode(req.templateCode());
        tpl.setChannel(req.channel().toUpperCase());
        tpl.setLanguage(req.language().toLowerCase());
        tpl.setSubjectTemplate(req.subjectTemplate());
        tpl.setBodyTemplate(req.bodyTemplate());
        tpl.setUpdatedAt(Instant.now());
        templateRepository.save(tpl);
        return Map.of("id", tpl.getId(), "language", tpl.getLanguage(), "channel", tpl.getChannel());
    }

    @Scheduled(fixedDelay = 300_000)
    @Transactional
    public void dispatchScheduledReminders() {
        // Rappels J-2, J-1, H-2 sur les rendez-vous confirmes a venir (E4)
        LocalDateTime now = LocalDateTime.now();
        List<Appointment> upcoming = appointmentRepository.findByStartTimeBetweenOrderByStartTimeAsc(
                now.plusHours(1), now.plusDays(2).plusHours(1));
        for (Appointment appt : upcoming) {
            if (appt.getStatus() != AppointmentStatus.CONFIRMED || appt.isPatientConfirmedAttendance()) {
                continue;
            }
            sendTemplatedReminderForAppointment(appt);
        }
    }

    @Transactional
    public Map<String, Object> triggerManualReminder(UUID appointmentId) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Rendez-vous introuvable."));
        sendTemplatedReminderForAppointment(appt);
        return Map.of("dispatched", true, "confirmToken", appt.getAttendanceConfirmToken());
    }

    private void sendTemplatedReminderForAppointment(Appointment appt) {
        UserAccount p = appt.getPatient();
        String lang = p.getPreferredLanguage() != null ? p.getPreferredLanguage() : "fr";
        String confirmUrl = "/confirmer-presence/" + appt.getAttendanceConfirmToken();

        NotificationTemplate tpl = templateRepository
                .findFirstByClinicIdAndTemplateCodeAndChannelAndLanguage(
                        appt.getClinic().getId(), "APPOINTMENT_REMINDER", "EMAIL", lang)
                .or(() -> templateRepository.findFirstByClinicIsNullAndTemplateCodeAndChannelAndLanguage(
                        "APPOINTMENT_REMINDER", "EMAIL", lang))
                .orElse(null);

        String body = tpl != null ? tpl.getBodyTemplate()
                : "Rappel RDV avec {{doctorName}} ({{clinicName}}) le {{dateTime}}. Confirmez : {{confirmUrl}}";
        String rendered = body
                .replace("{{patientName}}", p.getFullName())
                .replace("{{doctorName}}", "Dr " + appt.getDoctor().getUser().getFullName())
                .replace("{{clinicName}}", appt.getClinic().getName())
                .replace("{{dateTime}}", appt.getStartTime().toString())
                .replace("{{mode}}", appt.getMode().name())
                .replace("{{confirmUrl}}", confirmUrl);

        if (p.isNotifyWeb()) {
            Notification web = new Notification();
            web.setRecipient(p);
            web.setClinic(appt.getClinic());
            web.setAppointment(appt);
            web.setChannel("WEB");
            web.setCategory("REMINDER");
            web.setTitle("Rappel de consultation — Confirmation en un clic");
            web.setContent(rendered);
            web.setActionUrl(confirmUrl);
            notificationRepository.save(web);
        }
        if (p.isNotifySms()) {
            Notification sms = new Notification();
            sms.setRecipient(p);
            sms.setClinic(appt.getClinic());
            sms.setAppointment(appt);
            sms.setChannel("SMS");
            sms.setCategory("REMINDER");
            sms.setTitle("SMS simulé — Rappel RDV");
            sms.setContent(rendered);
            sms.setActionUrl(confirmUrl);
            notificationRepository.save(sms);
        }
    }

    public String nextSequentialInvoiceNumber(Clinic clinic) {
        clinicRepository.flush();
        int year = LocalDate.now().getYear();
        Long seq = jdbcTemplate.queryForObject("""
                INSERT INTO invoice_sequences (clinic_id, fiscal_year, last_number)
                VALUES (?, ?, 1)
                ON CONFLICT (clinic_id, fiscal_year)
                DO UPDATE SET last_number = invoice_sequences.last_number + 1
                RETURNING last_number
                """, Long.class, clinic.getId(), year);
        long num = seq != null ? seq : 1L;
        return String.format("FAC-%s-%d-%04d", clinic.getCode().toUpperCase(), year, num);
    }

    private BigDecimal calculateNetPayableMad(Appointment appt) {
        BigDecimal gross = appt.getFeeMad();
        if (appt.getInsuranceDeclared() != null && !appt.getInsuranceDeclared().isBlank()
                && appt.getMedicalAct() != null
                && appt.getMedicalAct().getInsuranceConventionRate().signum() > 0) {
            BigDecimal rate = appt.getMedicalAct().getInsuranceConventionRate();
            BigDecimal discount = gross.multiply(rate).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
            return gross.subtract(discount).max(BigDecimal.ZERO);
        }
        return gross;
    }

    private void dispatchConfirmationNotifications(Appointment appt, String invoiceNumber, BigDecimal amountMad) {
        UserAccount p = appt.getPatient();
        if (p.isNotifyWeb()) {
            Notification n = new Notification();
            n.setRecipient(p);
            n.setClinic(appt.getClinic());
            n.setAppointment(appt);
            n.setChannel("WEB");
            n.setCategory("PAYMENT_CONFIRMED");
            n.setTitle("Rendez-vous confirmé — Reçu " + invoiceNumber);
            n.setContent("Votre règlement simulé de " + amountMad + " MAD a été enregistré pour la consultation avec Dr "
                    + appt.getDoctor().getUser().getFullName() + " le " + appt.getStartTime() + ".");
            n.setActionUrl("/transactions");
            notificationRepository.save(n);
        }
    }

    private Map<String, Object> toTransactionDto(PaymentTransaction tx) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", tx.getId());
        m.put("appointmentId", tx.getAppointment().getId());
        m.put("patientName", tx.getPatient().getFullName());
        m.put("doctorName", "Dr " + tx.getAppointment().getDoctor().getUser().getFullName());
        m.put("clinicName", tx.getClinic().getName());
        m.put("amountMad", tx.getAmountMad());
        m.put("refundedAmountMad", tx.getRefundedAmountMad());
        m.put("currency", tx.getCurrency());
        m.put("paymentMethod", tx.getPaymentMethod());
        m.put("simulationScenario", tx.getSimulationScenario());
        m.put("cardLast4Masked", tx.getCardLast4Masked());
        m.put("status", tx.getStatus().name());
        m.put("invoiceNumber", tx.getInvoiceNumber());
        m.put("failureReason", tx.getFailureReason());
        m.put("paidAt", tx.getPaidAt());
        m.put("createdAt", tx.getCreatedAt());
        return m;
    }
}
