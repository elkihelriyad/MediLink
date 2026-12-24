package ma.ensasafi.medilink.service;

import ma.ensasafi.medilink.audit.AuditService;
import ma.ensasafi.medilink.common.CryptoService;
import ma.ensasafi.medilink.domain.entity.*;
import ma.ensasafi.medilink.domain.enums.*;
import ma.ensasafi.medilink.domain.repository.*;
import ma.ensasafi.medilink.security.AuthenticatedUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;

@Component
public class DemoDataSeeder implements ApplicationRunner {

    private static final String DEMO_TOTP_SECRET = "JBSWY3DPEHPK3PXP";

    private final boolean seedEnabled;
    private final ClinicRepository clinicRepository;
    private final UserAccountRepository userRepository;
    private final ClinicMembershipRepository membershipRepository;
    private final DependentProfileRepository dependentRepository;
    private final PatientConsentRepository consentRepository;
    private final DoctorProfileRepository doctorRepository;
    private final MedicalActRepository actRepository;
    private final WorkingScheduleRepository scheduleRepository;
    private final AppointmentRepository appointmentRepository;
    private final TeleconsultationSessionRepository teleSessionRepository;
    private final MedicalRecordRepository recordRepository;
    private final ConsultationNoteRepository noteRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final PaymentTransactionRepository paymentRepository;
    private final NotificationRepository notificationRepository;
    private final BillingAndNotificationService billingService;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public DemoDataSeeder(
            @Value("${medilink.demo.seed-enabled:false}") boolean seedEnabled,
            ClinicRepository clinicRepository,
            UserAccountRepository userRepository,
            ClinicMembershipRepository membershipRepository,
            DependentProfileRepository dependentRepository,
            PatientConsentRepository consentRepository,
            DoctorProfileRepository doctorRepository,
            MedicalActRepository actRepository,
            WorkingScheduleRepository scheduleRepository,
            AppointmentRepository appointmentRepository,
            TeleconsultationSessionRepository teleSessionRepository,
            MedicalRecordRepository recordRepository,
            ConsultationNoteRepository noteRepository,
            PrescriptionRepository prescriptionRepository,
            PaymentTransactionRepository paymentRepository,
            NotificationRepository notificationRepository,
            BillingAndNotificationService billingService,
            PasswordEncoder passwordEncoder,
            AuditService auditService) {
        this.seedEnabled = seedEnabled;
        this.clinicRepository = clinicRepository;
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
        this.dependentRepository = dependentRepository;
        this.consentRepository = consentRepository;
        this.doctorRepository = doctorRepository;
        this.actRepository = actRepository;
        this.scheduleRepository = scheduleRepository;
        this.appointmentRepository = appointmentRepository;
        this.teleSessionRepository = teleSessionRepository;
        this.recordRepository = recordRepository;
        this.noteRepository = noteRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.paymentRepository = paymentRepository;
        this.notificationRepository = notificationRepository;
        this.billingService = billingService;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!seedEnabled || clinicRepository.count() > 0) {
            return;
        }

        String hash = passwordEncoder.encode("MediLink2026!");

        // 1. Trois etablissements fictifs du reseau atlantique & Tensift
        Clinic safi = createClinic("SAF", "Clinique Atlantique Safi", "Safi",
                "48 Boulevard Kennedy, Plateau de Safi", "+212 524 46 21 00", "contact.safi@demo.medilink.ma", 24, "100.00");
        Clinic marrakech = createClinic("RAK", "Pôle Médical Tensift Marrakech", "Marrakech",
                "112 Avenue Mohammed VI, Guéliz", "+212 524 43 88 10", "contact.marrakech@demo.medilink.ma", 24, "120.00");
        Clinic essaouira = createClinic("ESS", "Centre Médical Mogador Essaouira", "Essaouira",
                "19 Avenue de l'Istiqlal", "+212 524 47 55 20", "contact.essaouira@demo.medilink.ma", 12, "80.00");

        // 2. Comptes des 5 roles (100 % fictifs — aucune identite d'etudiant du groupe)
        UserAccount superAdmin = createUser("superadmin@demo.medilink.ma", "+212 661 10 00 01",
                "Rachid", "Alami", LocalDate.of(1979, 3, 14), SystemRole.SUPER_ADMIN, hash, true);

        UserAccount adminSafi = createUser("admin.safi@demo.medilink.ma", "+212 661 10 00 02",
                "Leila", "Mansouri", LocalDate.of(1984, 7, 22), SystemRole.CLINIC_ADMIN, hash, true);
        assignClinic(adminSafi, safi, SystemRole.CLINIC_ADMIN);

        UserAccount secretarySafi = createUser("accueil.safi@demo.medilink.ma", "+212 661 10 00 03",
                "Samira", "Ouazzani", LocalDate.of(1993, 11, 5), SystemRole.SECRETARY, hash, false);
        assignClinic(secretarySafi, safi, SystemRole.SECRETARY);

        UserAccount docSalmaUser = createUser("dr.salma.idrissi@demo.medilink.ma", "+212 661 20 10 11",
                "Salma", "Idrissi", LocalDate.of(1986, 4, 18), SystemRole.DOCTOR, hash, true);
        assignClinic(docSalmaUser, safi, SystemRole.DOCTOR);
        assignClinic(docSalmaUser, essaouira, SystemRole.DOCTOR);
        DoctorProfile docSalma = createDoctor(docSalmaUser, "ORD-MA-41892", "CARDIO", "Cardiologie & Médecine vasculaire",
                "Spécialiste du suivi cardiovasculaire coordonné et de l'hypertension artérielle sur Safi et Essaouira.",
                "350.00", "300.00");

        UserAccount docOmarUser = createUser("dr.omar.cherkaoui@demo.medilink.ma", "+212 661 20 10 22",
                "Omar", "Cherkaoui", LocalDate.of(1982, 9, 9), SystemRole.DOCTOR, hash, true);
        assignClinic(docOmarUser, safi, SystemRole.DOCTOR);
        assignClinic(docOmarUser, marrakech, SystemRole.DOCTOR);
        DoctorProfile docOmar = createDoctor(docOmarUser, "ORD-MA-37410", "MED_GEN", "Médecine générale & Pédiatrie",
                "Prise en charge de premier recours, suivi pédiatrique et pathologies chroniques.",
                "250.00", "220.00");

        UserAccount docHajarUser = createUser("dr.hajar.fassi@demo.medilink.ma", "+212 661 20 10 33",
                "Hajar", "Fassi Fihri", LocalDate.of(1989, 1, 27), SystemRole.DOCTOR, hash, true);
        assignClinic(docHajarUser, marrakech, SystemRole.DOCTOR);
        DoctorProfile docHajar = createDoctor(docHajarUser, "ORD-MA-50214", "DERMATO", "Dermatologie clinique",
                "Consultations spécialisées et télé-suivi dermatologique au Pôle Médical Tensift.",
                "320.00", "280.00");

        // Patients fictifs
        UserAccount nadia = createUser("nadia.bennani@demo.medilink.ma", "+212 662 33 44 55",
                "Nadia", "Bennani", LocalDate.of(1990, 5, 16), SystemRole.PATIENT, hash, false);
        UserAccount karim = createUser("karim.tazi@demo.medilink.ma", "+212 662 77 88 99",
                "Karim", "Tazi", LocalDate.of(1976, 12, 3), SystemRole.PATIENT, hash, false);

        // Proche mineur rattache a Nadia (A3, RG3)
        DependentProfile youssef = new DependentProfile();
        youssef.setGuardian(nadia);
        youssef.setFirstName("Youssef");
        youssef.setLastName("Bennani");
        youssef.setBirthDate(LocalDate.now().minusYears(9));
        youssef.setGender("M");
        youssef.setRelationship("Fils (mineur)");
        youssef.setAllergies("Aucune allergie déclarée");
        dependentRepository.save(youssef);

        // Consentements initiaux loi 09-08
        saveConsent(nadia, "DATA_PROCESSING_09_08", safi, null);
        saveConsent(nadia, "CROSS_CLINIC_SHARING", essaouira, null);
        saveConsent(karim, "DATA_PROCESSING_09_08", marrakech, null);

        // Actes medicaux tarifes (E2)
        MedicalAct actCardio = createAct(safi, docSalma, "CONS-CARDIO", "Consultation spécialisée de cardiologie", 30, "350.00", true, "20.00");
        MedicalAct actEcg = createAct(safi, docSalma, "ECG-REPOS", "Consultation cardiologique + Électrocardiogramme", 45, "480.00", false, "25.00");
        MedicalAct actGen = createAct(safi, docOmar, "CONS-GEN", "Consultation de médecine générale", 30, "250.00", true, "20.00");
        createAct(marrakech, docHajar, "CONS-DERM", "Consultation de dermatologie", 30, "320.00", true, "15.00");

        // Plages de travail hebdomadaires (Lundi=1 .. Samedi=6) pour l'agenda Youcare
        for (int day = 1; day <= 6; day++) {
            // Dr Salma : Matin a Safi (08:30-13:00), Apres-midi teleconsultation ou Essaouira (14:30-18:30)
            createSchedule(docSalma, safi, day, LocalTime.of(8, 30), LocalTime.of(13, 0), 30, AppointmentMode.BOTH);
            createSchedule(docSalma, day % 2 == 0 ? essaouira : safi, day, LocalTime.of(14, 30), LocalTime.of(18, 30), 30, AppointmentMode.BOTH);

            // Dr Omar : Safi (09:00-13:00) & Marrakech (15:00-18:30)
            createSchedule(docOmar, safi, day, LocalTime.of(9, 0), LocalTime.of(13, 0), 30, AppointmentMode.BOTH);
            createSchedule(docOmar, marrakech, day, LocalTime.of(15, 0), LocalTime.of(18, 30), 30, AppointmentMode.BOTH);

            // Dr Hajar : Marrakech (09:00-17:00)
            createSchedule(docHajar, marrakech, day, LocalTime.of(9, 0), LocalTime.of(17, 0), 30, AppointmentMode.BOTH);
        }

        // Dossiers medicaux fictifs chiffres AES-256-GCM (D1)
        MedicalRecord recNadia = new MedicalRecord();
        recNadia.setPatient(nadia);
        recNadia.setOriginClinic(safi);
        recNadia.setBloodGroup("A+");
        recNadia.setAllergies("Pénicillines (Amoxicilline — éruption urticarienne documentée)");
        recNadia.setChronicConditions("Hypertension artérielle légère équilibrée depuis 2024");
        recNadia.setSurgicalHistory("Appendicectomie laparoscopique (2018)");
        recNadia.setFamilyHistory("Antécédent paternel d'hypertension artérielle");
        recNadia.setOngoingTreatments("Ramipril 5 mg (1 comprimé le matin)");
        recNadia.setVaccines("Tétanos-Diphtérie à jour (2024), Grippe saisonnière");
        recNadia.setLastVitalsJson("{\"ta\":\"124/78 mmHg\",\"fc\":\"71 bpm\",\"temp\":\"36.7 °C\",\"spo2\":\"99 %\",\"poids\":\"63 kg\"}");
        recordRepository.save(recNadia);

        MedicalRecord recKarim = new MedicalRecord();
        recKarim.setPatient(karim);
        recKarim.setOriginClinic(marrakech);
        recKarim.setBloodGroup("O+");
        recKarim.setAllergies("Aspirine / AINS");
        recKarim.setChronicConditions("Diabète de type 2 suivi au Pôle Médical Tensift Marrakech");
        recKarim.setOngoingTreatments("Metformine 850 mg matin et soir");
        recKarim.setVaccines("Schéma vaccinal adulte complet");
        recKarim.setLastVitalsJson("{\"ta\":\"132/82 mmHg\",\"fc\":\"76 bpm\",\"glycemie\":\"1.18 g/L\",\"spo2\":\"98 %\"}");
        recordRepository.save(recKarim);

        // Rendez-vous passes et du jour / lendemain pour alimenter dashboards, agenda Youcare et teleconsultation
        LocalDate today = LocalDate.now();

        // 1) Consultation passee terminee + note clinique + ordonnance signee QR + paiement MAD
        Appointment pastAppt = createAppointment(docSalma, safi, nadia, null, actCardio,
                LocalDateTime.of(today.minusDays(7), LocalTime.of(10, 0)),
                LocalDateTime.of(today.minusDays(7), LocalTime.of(10, 30)),
                AppointmentMode.IN_PERSON, AppointmentStatus.COMPLETED, new BigDecimal("350.00"),
                "Bilan tensionnel trimestriel et renouvellement thérapeutique");
        createPaidTransaction(pastAppt, safi, nadia, new BigDecimal("350.00"), "seed-idem-past-1");

        ConsultationNote note1 = new ConsultationNote();
        note1.setMedicalRecord(recNadia);
        note1.setAppointment(pastAppt);
        note1.setDoctor(docSalma);
        note1.setClinic(safi);
        note1.setChiefComplaint("Suivi trimestriel d'hypertension artérielle légère.");
        note1.setClinicalObservations("Tension artérielle stabilisée à 124/78 mmHg au repos, auscultation cardiopulmonaire normale, bonne tolérance du traitement.");
        note1.setDiagnosis("Hypertension artérielle essentielle équilibrée sous IEC.");
        note1.setTreatmentPlan("Poursuite du Ramipril 5 mg pendant 3 mois, contrôle biologique annuel et téléconsultation de suivi.");
        note1.setVitalsJson("{\"ta\":\"124/78 mmHg\",\"fc\":\"71 bpm\",\"temp\":\"36.7 °C\",\"spo2\":\"99 %\"}");
        noteRepository.save(note1);

        Prescription rx1 = new Prescription();
        rx1.setPatient(nadia);
        rx1.setDoctor(docSalma);
        rx1.setClinic(safi);
        rx1.setAppointment(pastAppt);
        rx1.setConsultationNote(note1);
        rx1.setVersionNumber(1);
        rx1.setStatus(PrescriptionStatus.SIGNED);
        rx1.setGeneralInstructions("Prise régulière le matin. Mesure tensionnelle hebdomadaire au repos et régime modéré en sel.");
        rx1.setValidUntil(today.plusMonths(3));
        rx1.setSignedAt(Instant.now().minusSeconds(7 * 86400L));

        PrescriptionLine l1 = new PrescriptionLine();
        l1.setPrescription(rx1);
        l1.setLineOrder(1);
        l1.setMedicationName("Ramipril 5 mg");
        l1.setActiveSubstance("Ramipril");
        l1.setDosage("Comprimé sécable 5 mg");
        l1.setPosology("1 comprimé chaque matin à heure fixe");
        l1.setAdministrationRoute("Voie orale");
        l1.setDurationDays(90);
        l1.setSpecificInstructions("Ne pas associer d'anti-inflammatoire sans avis médical.");
        rx1.getLines().add(l1);

        String sigHash = CryptoService.sha256Hex("SEED-RX-NADIA-V1-" + docSalma.getLicenseNumber());
        rx1.setSignatureHash(sigHash);
        rx1.setVerificationCode("RX-2026-" + sigHash.substring(0, 10).toUpperCase());
        prescriptionRepository.save(rx1);

        // 2) Teleconsultation confirmee AUJOURD'HUI prete a etre rejointe entre Nadia et Dr Salma !
        Appointment todayVideo = createAppointment(docSalma, safi, nadia, null, actCardio,
                LocalDateTime.of(today, LocalTime.of(15, 0)),
                LocalDateTime.of(today, LocalTime.of(15, 30)),
                AppointmentMode.VIDEO, AppointmentStatus.CONFIRMED, new BigDecimal("300.00"),
                "Téléconsultation de contrôle tensionnel et lecture du bilan biologique");
        TeleconsultationSession liveReadySession = new TeleconsultationSession();
        liveReadySession.setAppointment(todayVideo);
        liveReadySession.setRoomCode("ML-SAFI-DEMO");
        liveReadySession.setStatus(TeleconsultationStatus.PATIENT_WAITING);
        liveReadySession.setPatientWaitingSince(Instant.now().minusSeconds(180));
        teleSessionRepository.save(liveReadySession);
        createPaidTransaction(todayVideo, safi, nadia, new BigDecimal("300.00"), "seed-idem-today-video");

        // 3) Autres rendez-vous du jour et de la semaine pour un agenda Youcare riche et réaliste
        Appointment todayMorning = createAppointment(docSalma, safi, karim, null, actEcg,
                LocalDateTime.of(today, LocalTime.of(9, 30)),
                LocalDateTime.of(today, LocalTime.of(10, 15)),
                AppointmentMode.IN_PERSON, AppointmentStatus.CONFIRMED, new BigDecimal("480.00"),
                "Bilan cardiologique préventif avec ECG 12 dérivations");
        createPaidTransaction(todayMorning, safi, karim, new BigDecimal("480.00"), "seed-idem-karim-1");

        Appointment tomorrowPed = createAppointment(docOmar, safi, nadia, youssef, actGen,
                LocalDateTime.of(today.plusDays(1), LocalTime.of(11, 0)),
                LocalDateTime.of(today.plusDays(1), LocalTime.of(11, 30)),
                AppointmentMode.IN_PERSON, AppointmentStatus.CONFIRMED, new BigDecimal("250.00"),
                "Visite pédiatrique de contrôle scolaire (Youssef Bennani)");
        createPaidTransaction(tomorrowPed, safi, nadia, new BigDecimal("250.00"), "seed-idem-youssef-1");

        createAppointment(docSalma, essaouira, nadia, null, actCardio,
                LocalDateTime.of(today.plusDays(2), LocalTime.of(16, 0)),
                LocalDateTime.of(today.plusDays(2), LocalTime.of(16, 30)),
                AppointmentMode.IN_PERSON, AppointmentStatus.CONFIRMED, new BigDecimal("350.00"),
                "Suivi inter-établissements Essaouira");

        // Notification de bienvenue
        Notification welcome = new Notification();
        welcome.setRecipient(nadia);
        welcome.setClinic(safi);
        welcome.setAppointment(todayVideo);
        welcome.setChannel("WEB");
        welcome.setCategory("TELECONSULTATION_READY");
        welcome.setTitle("Salle de téléconsultation ouverte — Dr Salma Idrissi");
        welcome.setContent("Votre téléconsultation prévue aujourd'hui à 15h00 est prête. Vous pouvez vérifier votre caméra et rejoindre la salle.");
        welcome.setActionUrl("/teleconsultation/" + todayVideo.getId());
        notificationRepository.save(welcome);

        // Premier maillon d'audit chaine SHA-256
        AuthenticatedUser sysActor = new AuthenticatedUser(
                superAdmin.getId(), superAdmin.getEmail(), superAdmin.getFullName(),
                SystemRole.SUPER_ADMIN, Set.of(safi.getId(), marrakech.getId(), essaouira.getId()), null);
        auditService.record(sysActor, safi.getId(), null, "DEMO_ENVIRONMENT_INITIALIZED",
                "SYSTEM", "MEDILINK-SAFI-NETWORK", "127.0.0.1",
                "Initialisation reproductible des 3 cliniques et comptes de démonstration fictifs", false);
    }

    private Clinic createClinic(String code, String name, String city, String address, String phone, String email, int cutoff, String fee) {
        Clinic c = new Clinic();
        c.setCode(code);
        c.setName(name);
        c.setCity(city);
        c.setAddress(address);
        c.setPhone(phone);
        c.setEmail(email);
        c.setCancellationCutoffHours(cutoff);
        c.setLateCancellationFeeMad(new BigDecimal(fee));
        return clinicRepository.saveAndFlush(c);
    }

    private UserAccount createUser(String email, String phone, String first, String last, LocalDate birth,
                                   SystemRole role, String pwdHash, boolean twoFactor) {
        UserAccount u = new UserAccount();
        u.setEmail(email);
        u.setPhone(phone);
        u.setFirstName(first);
        u.setLastName(last);
        u.setBirthDate(birth);
        u.setPrimaryRole(role);
        u.setPasswordHash(pwdHash);
        u.setEmailVerified(true);
        if (twoFactor) {
            u.setTwoFactorEnabled(true);
            u.setTotpSecret(DEMO_TOTP_SECRET);
        }
        return userRepository.save(u);
    }

    private void assignClinic(UserAccount u, Clinic c, SystemRole role) {
        ClinicMembership cm = new ClinicMembership();
        cm.setUser(u);
        cm.setClinic(c);
        cm.setRoleInClinic(role);
        membershipRepository.save(cm);
    }

    private DoctorProfile createDoctor(UserAccount u, String license, String specCode, String specName,
                                       String bio, String feeInPerson, String feeVideo) {
        DoctorProfile d = new DoctorProfile();
        d.setUser(u);
        d.setLicenseNumber(license);
        d.setSpecialtyCode(specCode);
        d.setSpecialtyName(specName);
        d.setBiography(bio);
        d.setConsultationFeeMad(new BigDecimal(feeInPerson));
        d.setTeleconsultationFeeMad(new BigDecimal(feeVideo));
        return doctorRepository.save(d);
    }

    private void saveConsent(UserAccount patient, String type, Clinic clinic, String masked) {
        PatientConsent pc = new PatientConsent();
        pc.setPatient(patient);
        pc.setConsentType(type);
        pc.setPolicyVersion("v1.0-0908");
        pc.setGranted(true);
        pc.setTargetClinic(clinic);
        pc.setMaskedSections(masked);
        pc.setIpAddress("127.0.0.1");
        consentRepository.save(pc);
    }

    private MedicalAct createAct(Clinic c, DoctorProfile d, String code, String label, int min,
                                 String price, boolean videoOk, String convRate) {
        MedicalAct a = new MedicalAct();
        a.setClinic(c);
        a.setDoctor(d);
        a.setCode(code);
        a.setLabel(label);
        a.setDurationMinutes(min);
        a.setPriceMad(new BigDecimal(price));
        a.setTeleconsultationCompatible(videoOk);
        a.setInsuranceConventionRate(new BigDecimal(convRate));
        return actRepository.save(a);
    }

    private void createSchedule(DoctorProfile d, Clinic c, int day, LocalTime start, LocalTime end, int step, AppointmentMode mode) {
        WorkingSchedule ws = new WorkingSchedule();
        ws.setDoctor(d);
        ws.setClinic(c);
        ws.setDayOfWeek(day);
        ws.setStartTime(start);
        ws.setEndTime(end);
        ws.setSlotDurationMinutes(step);
        ws.setAllowedMode(mode);
        scheduleRepository.save(ws);
    }

    private Appointment createAppointment(DoctorProfile doc, Clinic clinic, UserAccount patient, DependentProfile dep,
                                          MedicalAct act, LocalDateTime start, LocalDateTime end,
                                          AppointmentMode mode, AppointmentStatus status, BigDecimal fee, String reason) {
        Appointment a = new Appointment();
        a.setDoctor(doc);
        a.setClinic(clinic);
        a.setPatient(patient);
        a.setDependent(dep);
        a.setMedicalAct(act);
        a.setStartTime(start);
        a.setEndTime(end);
        a.setMode(mode);
        a.setStatus(status);
        a.setFeeMad(fee);
        a.setReason(reason);
        a.setAttendanceConfirmToken(UUID.randomUUID().toString().replace("-", ""));
        a.setCreatedBy(patient);
        return appointmentRepository.save(a);
    }

    private void createPaidTransaction(Appointment appt, Clinic clinic, UserAccount patient, BigDecimal amount, String idemKey) {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setAppointment(appt);
        tx.setClinic(clinic);
        tx.setPatient(patient);
        tx.setAmountMad(amount);
        tx.setCurrency("MAD");
        tx.setPaymentMethod("SIMULATED_CARD");
        tx.setSimulationScenario("APPROVE");
        tx.setCardLast4Masked("4242");
        tx.setStatus(PaymentStatus.PAID);
        tx.setIdempotencyKey(idemKey);
        tx.setInvoiceNumber(billingService.nextSequentialInvoiceNumber(clinic));
        tx.setPaidAt(Instant.now());
        paymentRepository.save(tx);
    }
}
