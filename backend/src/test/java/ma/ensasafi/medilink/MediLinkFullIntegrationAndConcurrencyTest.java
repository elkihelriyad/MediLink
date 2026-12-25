package ma.ensasafi.medilink;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.ensasafi.medilink.audit.AuditService;
import ma.ensasafi.medilink.domain.entity.*;
import ma.ensasafi.medilink.domain.enums.*;
import ma.ensasafi.medilink.domain.repository.*;
import ma.ensasafi.medilink.security.AuthenticatedUser;
import ma.ensasafi.medilink.security.TotpService;
import ma.ensasafi.medilink.service.SchedulingAndBookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MediLinkFullIntegrationAndConcurrencyTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TotpService totpService;
    @Autowired private AuditService auditService;
    @Autowired private SchedulingAndBookingService bookingService;

    @Autowired private ClinicRepository clinicRepository;
    @Autowired private UserAccountRepository userRepository;
    @Autowired private ClinicMembershipRepository membershipRepository;
    @Autowired private DoctorProfileRepository doctorRepository;
    @Autowired private WorkingScheduleRepository scheduleRepository;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private WaitlistEntryRepository waitlistRepository;
    @Autowired private MedicalRecordRepository medicalRecordRepository;

    private Clinic clinicA;
    private Clinic clinicB;
    private DoctorProfile sharedDoctor;
    private DoctorProfile clinicBOnlyDoctor;
    private String doctorASecret;
    private String doctorBSecret;
    private String adminASecret;

    @BeforeEach
    void setupCleanFixture() {
        jdbcTemplate.execute("""
            TRUNCATE TABLE consultation_messages, teleconsultation_sessions, prescription_lines,
            prescriptions, consultation_notes, emergency_access_grants, medical_documents,
            medical_records, payment_transactions, invoice_sequences, notifications,
            waitlist_entries, appointments, schedule_exceptions, working_schedules,
            medical_acts, doctors, patient_consents, dependent_profiles, user_sessions,
            clinic_memberships, users, clinics, audit_logs RESTART IDENTITY CASCADE
            """);

        String pwd = passwordEncoder.encode("TestPass2026!");

        clinicA = new Clinic();
        clinicA.setCode("CLINA");
        clinicA.setName("Clinique Test Safi A");
        clinicA.setCity("Safi");
        clinicA.setAddress("10 Rue de l'Océan");
        clinicA.setPhone("+212524000001");
        clinicA.setEmail("a@test.medilink.ma");
        clinicA.setCancellationCutoffHours(24);
        clinicA.setLateCancellationFeeMad(new BigDecimal("100.00"));
        clinicRepository.saveAndFlush(clinicA);

        clinicB = new Clinic();
        clinicB.setCode("CLINB");
        clinicB.setName("Clinique Test Marrakech B");
        clinicB.setCity("Marrakech");
        clinicB.setAddress("20 Avenue Guéliz");
        clinicB.setPhone("+212524000002");
        clinicB.setEmail("b@test.medilink.ma");
        clinicRepository.saveAndFlush(clinicB);

        // Doctor exercising in Clinic A (and testing multi-clinic overlap with B)
        doctorASecret = totpService.generateBase32Secret();
        UserAccount docUserA = createVerifiedUser("doc.a@test.medilink.ma", "Karima", "Berrada", SystemRole.DOCTOR, pwd, doctorASecret);
        linkClinic(docUserA, clinicA, SystemRole.DOCTOR);
        sharedDoctor = new DoctorProfile();
        sharedDoctor.setUser(docUserA);
        sharedDoctor.setLicenseNumber("ORD-TEST-A01");
        sharedDoctor.setSpecialtyCode("CARDIO");
        sharedDoctor.setSpecialtyName("Cardiologie");
        sharedDoctor.setConsultationFeeMad(new BigDecimal("350.00"));
        sharedDoctor.setTeleconsultationFeeMad(new BigDecimal("300.00"));
        doctorRepository.saveAndFlush(sharedDoctor);

        for (int d = 1; d <= 7; d++) {
            WorkingSchedule ws = new WorkingSchedule();
            ws.setDoctor(sharedDoctor);
            ws.setClinic(clinicA);
            ws.setDayOfWeek(d);
            ws.setStartTime(LocalTime.of(8, 0));
            ws.setEndTime(LocalTime.of(18, 0));
            ws.setSlotDurationMinutes(30);
            ws.setAllowedMode(AppointmentMode.BOTH);
            scheduleRepository.save(ws);
        }

        // Doctor exercising ONLY in Clinic B
        doctorBSecret = totpService.generateBase32Secret();
        UserAccount docUserB = createVerifiedUser("doc.b@test.medilink.ma", "Yassine", "Chraibi", SystemRole.DOCTOR, pwd, doctorBSecret);
        linkClinic(docUserB, clinicB, SystemRole.DOCTOR);
        clinicBOnlyDoctor = new DoctorProfile();
        clinicBOnlyDoctor.setUser(docUserB);
        clinicBOnlyDoctor.setLicenseNumber("ORD-TEST-B02");
        clinicBOnlyDoctor.setSpecialtyCode("MED_GEN");
        clinicBOnlyDoctor.setSpecialtyName("Médecine générale");
        clinicBOnlyDoctor.setConsultationFeeMad(new BigDecimal("250.00"));
        clinicBOnlyDoctor.setTeleconsultationFeeMad(new BigDecimal("220.00"));
        doctorRepository.saveAndFlush(clinicBOnlyDoctor);

        // Secretary & Admin in Clinic A
        UserAccount secA = createVerifiedUser("sec.a@test.medilink.ma", "Nora", "Filali", SystemRole.SECRETARY, pwd, null);
        linkClinic(secA, clinicA, SystemRole.SECRETARY);

        adminASecret = totpService.generateBase32Secret();
        UserAccount admA = createVerifiedUser("adm.a@test.medilink.ma", "Hassan", "Kettani", SystemRole.CLINIC_ADMIN, pwd, adminASecret);
        linkClinic(admA, clinicA, SystemRole.CLINIC_ADMIN);
    }

    @Test
    void rec1_500SimultaneousBookingsOn50SlotsProduceExactly50AppointmentsWithZeroDoubleBooking() throws Exception {
        // Preparation de 20 patients fictifs distincts concourant sur 50 creneaux (10 requetes concurrentes par creneau = 500 reservations simultanees !)
        String pwd = passwordEncoder.encode("TestPass2026!");
        List<UserAccount> patients = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            patients.add(createVerifiedUser("concurrent.p" + i + "@test.medilink.ma", "Pat" + i, "Test", SystemRole.PATIENT, pwd, null));
        }

        LocalDate baseDate = LocalDate.now().plusDays(10);
        List<LocalDateTime> fiftyDistinctSlots = new ArrayList<>();
        for (int dayOffset = 0; dayOffset < 5; dayOffset++) {
            LocalDate day = baseDate.plusDays(dayOffset);
            for (int slotIdx = 0; slotIdx < 10; slotIdx++) {
                fiftyDistinctSlots.add(LocalDateTime.of(day, LocalTime.of(8, 0).plusMinutes(slotIdx * 30L)));
            }
        }
        assertThat(fiftyDistinctSlots).hasSize(50);

        int totalConcurrentRequests = 500;
        ExecutorService pool = Executors.newFixedThreadPool(48);
        CountDownLatch ready = new CountDownLatch(totalConcurrentRequests);
        CountDownLatch gun = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger(0);
        AtomicInteger rejectedConflict = new AtomicInteger(0);
        AtomicInteger unexpectedErrors = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        for (int reqIdx = 0; reqIdx < totalConcurrentRequests; reqIdx++) {
            final int idx = reqIdx;
            futures.add(pool.submit(() -> {
                UserAccount p = patients.get(idx % patients.size());
                LocalDateTime targetSlot = fiftyDistinctSlots.get(idx % 50);
                // Alternance entre Clinique A et Clinique B sur le MEME medecin pour prouver RG1 (anti-chevauchement inter-etablissements) !
                UUID targetClinicId = (idx % 2 == 0) ? clinicA.getId() : clinicB.getId();
                AuthenticatedUser actor = new AuthenticatedUser(
                        p.getId(), p.getEmail(), p.getFullName(), SystemRole.PATIENT, Set.of(), null);

                SchedulingAndBookingService.BookAppointmentRequest bookReq =
                        new SchedulingAndBookingService.BookAppointmentRequest(
                                sharedDoctor.getId(),
                                targetClinicId,
                                p.getId(),
                                null,
                                null,
                                null,
                                null,
                                targetSlot,
                                30,
                                AppointmentMode.VIDEO,
                                "Test de charge concurrent 500/50",
                                null,
                                1,
                                false
                        );

                ready.countDown();
                try {
                    gun.await(15, TimeUnit.SECONDS);
                    bookingService.bookAppointment(actor, bookReq, "127.0.0.1");
                    succeeded.incrementAndGet();
                } catch (Exception ex) {
                    if (ex.getMessage() != null && (ex.getMessage().contains("n'est plus disponible")
                            || ex.getMessage().contains("déjà")
                            || ex.getMessage().contains("excl_doctor_overlapping_appointments"))) {
                        rejectedConflict.incrementAndGet();
                    } else {
                        unexpectedErrors.incrementAndGet();
                    }
                }
            }));
        }

        ready.await(15, TimeUnit.SECONDS);
        gun.countDown();
        for (Future<?> f : futures) {
            f.get(45, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(unexpectedErrors.get()).isZero();
        assertThat(succeeded.get()).isEqualTo(50);
        assertThat(rejectedConflict.get()).isEqualTo(450);
        assertThat(appointmentRepository.count()).isEqualTo(50L);
    }

    @Test
    void fullEndToEndLifecycle_Auth2faPkce_RbacIsolation_EncryptedEhr_BreakGlass_ImmutableQrPrescription_IdempotentPayment_AndAuditChain() throws Exception {
        // 1. Inscription patient avec OTP + Consentement loi 09-08 (A1)
        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "amina.mansour@test.medilink.ma",
                                  "phone": "+212661998877",
                                  "password": "PatientStrong2026!",
                                  "firstName": "Amina",
                                  "lastName": "Mansour",
                                  "birthDate": "1992-06-15",
                                  "consentAccepted": true,
                                  "policyVersion": "v1.0-0908"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OTP_REQUIRED"))
                .andReturn();

        UserAccount amina = userRepository.findByEmailIgnoreCase("amina.mansour@test.medilink.ma").orElseThrow();
        // Simuler verification OTP avec le bon usage REGISTER_VERIFY et verifier l'absence de fuite du secret dans la reponse
        assertThat(regRes.getResponse().getContentAsString()).doesNotContain("demoOtpHint");
        amina.setOtpPurpose("REGISTER_VERIFY");
        amina.setOtpCodeHash(ma.ensasafi.medilink.common.CryptoService.sha256Hex("123456"));
        amina.setOtpExpiresAt(Instant.now().plusSeconds(300));
        amina.setOtpAttempts(0);
        userRepository.saveAndFlush(amina);

        MvcResult otpRes = mockMvc.perform(post("/api/v1/auth/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "amina.mansour@test.medilink.ma", "otpCode": "123456"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUTHENTICATED"))
                .andReturn();

        JsonNode patientSession = objectMapper.readTree(otpRes.getResponse().getContentAsString());
        String patientJwt = patientSession.get("accessToken").asText();

        // Verification OAuth2 PKCE S256 (Phase 4)
        String verifier = "medilink-pkce-code-verifier-high-entropy-string-2026";
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        MvcResult pkceAuth = mockMvc.perform(post("/api/v1/auth/pkce/authorize")
                        .header("Authorization", "Bearer " + patientJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codeChallenge\":\"" + challenge + "\",\"codeChallengeMethod\":\"S256\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String authCode = objectMapper.readTree(pkceAuth.getResponse().getContentAsString()).get("authorizationCode").asText();
        mockMvc.perform(post("/api/v1/auth/pkce/token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"authorizationCode\":\"" + authCode + "\",\"codeVerifier\":\"" + verifier + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        // 2. Rattachement proche mineur (A3, RG3)
        mockMvc.perform(post("/api/v1/patients/me/dependents")
                        .header("Authorization", "Bearer " + patientJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "firstName": "Sami",
                                  "lastName": "Mansour",
                                  "birthDate": "2018-04-10",
                                  "relationship": "Fils"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.minor").value(true));

        // 3. Connexion Medecin A avec 2FA TOTP obligatoire (A2)
        String docAToken = loginWith2fa("doc.a@test.medilink.ma", "TestPass2026!", doctorASecret);
        String docBToken = loginWith2fa("doc.b@test.medilink.ma", "TestPass2026!", doctorBSecret);
        String adminAToken = loginWith2fa("adm.a@test.medilink.ma", "TestPass2026!", adminASecret);
        String secAToken = loginDirect("sec.a@test.medilink.ma", "TestPass2026!");

        // 4. Recherche de disponibilites (< 400 ms - NF1, B2) & Reservation atomique avec verrou 5 min (B3)
        LocalDate slotDate = LocalDate.now().plusDays(3);
        long t0 = System.currentTimeMillis();
        mockMvc.perform(get("/api/v1/public/doctors/" + sharedDoctor.getId() + "/slots")
                        .param("date", slotDate.toString())
                        .param("mode", "VIDEO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].available").value(true));
        assertThat(System.currentTimeMillis() - t0).isLessThan(400L);

        LocalDateTime chosenStart = LocalDateTime.of(slotDate, LocalTime.of(10, 0));
        MvcResult bookRes = mockMvc.perform(post("/api/v1/appointments")
                        .header("Authorization", "Bearer " + patientJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "doctorId": "%s",
                                  "clinicId": "%s",
                                  "startTime": "%s",
                                  "mode": "VIDEO",
                                  "reason": "Suivi cardiologique"
                                }
                                """.formatted(sharedDoctor.getId(), clinicA.getId(), chosenStart)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("LOCKED"))
                .andReturn();
        String appointmentId = objectMapper.readTree(bookRes.getResponse().getContentAsString()).get("id").asText();

        // 5. Paiement simule MAD : refus PAN reel + idempotence + numerotation sequentielle (E1, E3)
        mockMvc.perform(post("/api/v1/payments/checkout")
                        .header("Authorization", "Bearer " + patientJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "appointmentId": "%s",
                                  "idempotencyKey": "idem-pan-reject",
                                  "simulationScenario": "APPROVE",
                                  "forbiddenRawPanCheck": "4532123456789012"
                                }
                                """.formatted(appointmentId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REAL_CARD_DATA_FORBIDDEN"));

        String checkoutBody = """
                {
                  "appointmentId": "%s",
                  "idempotencyKey": "idem-amina-001",
                  "simulationScenario": "APPROVE",
                  "holderDisplayName": "Amina Mansour",
                  "maskedTestLast4": "4242"
                }
                """.formatted(appointmentId);

        MvcResult pay1 = mockMvc.perform(post("/api/v1/payments/checkout")
                        .header("Authorization", "Bearer " + patientJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkoutBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.invoiceNumber").value("FAC-CLINA-" + LocalDate.now().getYear() + "-0001"))
                .andReturn();

        // Rejouer exactement la meme cle d'idempotence renvoie la meme facture sans doublon
        mockMvc.perform(post("/api/v1/payments/checkout")
                        .header("Authorization", "Bearer " + patientJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkoutBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiceNumber").value("FAC-CLINA-" + LocalDate.now().getYear() + "-0001"));

        String txId = objectMapper.readTree(pay1.getResponse().getContentAsString()).get("id").asText();
        byte[] invoicePdf = mockMvc.perform(get("/api/v1/payments/" + txId + "/receipt-pdf")
                        .header("Authorization", "Bearer " + patientJwt))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(invoicePdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");

        // 6. Cloisonnement strict RG2 : Secretaire et Admin bloques (403) sur le dossier medical !
        mockMvc.perform(get("/api/v1/ehr/patients/" + amina.getId())
                        .header("Authorization", "Bearer " + secAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/ehr/patients/" + amina.getId())
                        .header("Authorization", "Bearer " + adminAToken))
                .andExpect(status().isForbidden());

        // 7. Medecin A renseigne le dossier chiffre AES-256-GCM (D1) -> verification chiffrement physique SQL !
        mockMvc.perform(put("/api/v1/ehr/patients/" + amina.getId())
                        .header("Authorization", "Bearer " + docAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "originClinicId": "%s",
                                  "bloodGroup": "A+",
                                  "allergies": "Pénicillines (Amoxicilline)",
                                  "chronicConditions": "Asthme léger",
                                  "familyHistory": "Diabète maternel"
                                }
                                """.formatted(clinicA.getId())))
                .andExpect(status().isOk());

        String rawDbAllergies = jdbcTemplate.queryForObject(
                "SELECT allergies_enc FROM medical_records WHERE patient_user_id = ?",
                String.class, amina.getId());
        assertThat(rawDbAllergies).startsWith("ENCv1:").doesNotContain("Amoxicilline");

        // 8. REC2 : Medecin B (Clinique B) bloque sans consentement (403) !
        mockMvc.perform(get("/api/v1/ehr/patients/" + amina.getId())
                        .header("Authorization", "Bearer " + docBToken))
                .andExpect(status().isForbidden());

        // D2 : Amina accorde le partage a la Clinique B en masquant FAMILY_HISTORY
        mockMvc.perform(post("/api/v1/patients/me/consents")
                        .header("Authorization", "Bearer " + patientJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "consentType": "CROSS_CLINIC_SHARING",
                                  "targetClinicId": "%s",
                                  "granted": true,
                                  "maskedSections": "FAMILY_HISTORY"
                                }
                                """.formatted(clinicB.getId())))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/ehr/patients/" + amina.getId())
                        .header("Authorization", "Bearer " + docBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chronicConditions").value("Asthme léger"))
                .andExpect(jsonPath("$.familyHistory").value("[Rubrique masquée par le consentement du patient]"));

        // Revocation du consentement puis declenchement Bris de glace motive (D7)
        mockMvc.perform(post("/api/v1/patients/me/consents")
                        .header("Authorization", "Bearer " + patientJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "consentType": "CROSS_CLINIC_SHARING",
                                  "targetClinicId": "%s",
                                  "granted": false
                                }
                                """.formatted(clinicB.getId())))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/ehr/patients/" + amina.getId())
                        .header("Authorization", "Bearer " + docBToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/ehr/patients/" + amina.getId() + "/break-glass")
                        .header("Authorization", "Bearer " + docBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "clinicId": "%s",
                                  "justification": "Urgence vitale aux urgences de Marrakech : détresse respiratoire aiguë"
                                }
                                """.formatted(clinicB.getId())))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/ehr/patients/" + amina.getId())
                        .header("Authorization", "Bearer " + docBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emergencyAccessActive").value(true));

        // 9. Ordonnance : blocage allergie Amoxicilline (D3), puis signature QR, PDF et amendement v2 (D4, RG4, REC4)
        mockMvc.perform(post("/api/v1/prescriptions")
                        .header("Authorization", "Bearer " + docAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "patientUserId": "%s",
                                  "clinicId": "%s",
                                  "signImmediately": true,
                                  "lines": [
                                    {
                                      "medicationName": "Amoxicilline Sothema 1 g",
                                      "dosage": "1 g",
                                      "posology": "1 matin et soir",
                                      "durationDays": 7
                                    }
                                  ]
                                }
                                """.formatted(amina.getId(), clinicA.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALLERGY_SAFETY_BLOCK"));

        MvcResult rx1Res = mockMvc.perform(post("/api/v1/prescriptions")
                        .header("Authorization", "Bearer " + docAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "patientUserId": "%s",
                                  "clinicId": "%s",
                                  "generalInstructions": "Repos et hydratation",
                                  "signImmediately": true,
                                  "lines": [
                                    {
                                      "medicationName": "Doliprane 1000 mg",
                                      "dosage": "1000 mg",
                                      "posology": "1 comprimé toutes les 8 heures",
                                      "durationDays": 5
                                    }
                                  ]
                                }
                                """.formatted(amina.getId(), clinicA.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SIGNED"))
                .andExpect(jsonPath("$.versionNumber").value(1))
                .andReturn();

        JsonNode rx1Json = objectMapper.readTree(rx1Res.getResponse().getContentAsString());
        String rx1Id = rx1Json.get("id").asText();
        String verifyCode1 = rx1Json.get("verificationCode").asText();

        mockMvc.perform(get("/api/v1/public/prescriptions/verify/" + verifyCode1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authentic").value(true))
                .andExpect(jsonPath("$.currentlyActiveVersion").value(true));

        byte[] rxPdf = mockMvc.perform(get("/api/v1/prescriptions/" + rx1Id + "/pdf")
                        .header("Authorization", "Bearer " + patientJwt))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(rxPdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");

        // Amendement immuable -> cree v2 et passe v1 en SUPERSEDED (REC4)
        mockMvc.perform(post("/api/v1/prescriptions/" + rx1Id + "/amend")
                        .header("Authorization", "Bearer " + docAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "patientUserId": "%s",
                                  "clinicId": "%s",
                                  "generalInstructions": "Durée prolongée à 7 jours",
                                  "signImmediately": true,
                                  "lines": [
                                    {
                                      "medicationName": "Doliprane 1000 mg",
                                      "dosage": "1000 mg",
                                      "posology": "1 comprimé toutes les 8 heures",
                                      "durationDays": 7
                                    }
                                  ]
                                }
                                """.formatted(amina.getId(), clinicA.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionNumber").value(2))
                .andExpect(jsonPath("$.previousVersionId").value(rx1Id));

        mockMvc.perform(get("/api/v1/public/prescriptions/verify/" + verifyCode1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUPERSEDED"))
                .andExpect(jsonPath("$.currentlyActiveVersion").value(false));

        // 10. Upload document securise : rejet binaire executable, acceptation vrai PDF (D5)
        MockMultipartFile fakeExe = new MockMultipartFile(
                "file", "malware.exe", "application/octet-stream", "MZ_EXECUTABLE_HEADER".getBytes());
        mockMvc.perform(multipart("/api/v1/documents/upload")
                        .file(fakeExe)
                        .param("patientUserId", amina.getId().toString())
                        .param("title", "Fichier suspect")
                        .header("Authorization", "Bearer " + patientJwt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNSAFE_FILE_TYPE"));

        MockMultipartFile realPdf = new MockMultipartFile(
                "file", "bilan.pdf", "application/pdf", "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n".getBytes());
        mockMvc.perform(multipart("/api/v1/documents/upload")
                        .file(realPdf)
                        .param("patientUserId", amina.getId().toString())
                        .param("title", "Bilan sanguin complet")
                        .header("Authorization", "Bearer " + patientJwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mimeType").value("application/pdf"));

        // 11. Liste d'attente intelligente (B5) + Annulation liberant le creneau
        UserAccount waiter = createVerifiedUser("waiter@test.medilink.ma", "Mehdi", "Tahiri", SystemRole.PATIENT,
                passwordEncoder.encode("TestPass2026!"), null);
        String waiterJwt = loginDirect("waiter@test.medilink.ma", "TestPass2026!");
        mockMvc.perform(post("/api/v1/waitlist")
                        .header("Authorization", "Bearer " + waiterJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "doctorId": "%s",
                                  "clinicId": "%s",
                                  "preferredDate": "%s",
                                  "mode": "VIDEO"
                                }
                                """.formatted(sharedDoctor.getId(), clinicA.getId(), slotDate)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/appointments/" + appointmentId + "/cancel")
                        .header("Authorization", "Bearer " + patientJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Empêchement professionnel\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        List<WaitlistEntry> waiterEntries = waitlistRepository.findByPatientIdOrderByCreatedAtDesc(waiter.getId());
        assertThat(waiterEntries).hasSize(1);
        assertThat(waiterEntries.get(0).getStatus()).isEqualTo("OFFERED");

        // 12. Verification cryptographique finale de toute la chaine d'audit SHA-256 (D6)
        Map<String, Object> chainVerification = auditService.verifyChainIntegrity();
        assertThat(chainVerification.get("valid")).isEqualTo(true);
        assertThat((Integer) chainVerification.get("checkedEntries")).isGreaterThan(10);
    }

    private UserAccount createVerifiedUser(String email, String first, String last, SystemRole role, String pwdHash, String totpSecret) {
        UserAccount u = new UserAccount();
        u.setEmail(email);
        u.setFirstName(first);
        u.setLastName(last);
        u.setPrimaryRole(role);
        u.setPasswordHash(pwdHash);
        u.setEmailVerified(true);
        if (totpSecret != null) {
            u.setTwoFactorEnabled(true);
            u.setTotpSecret(totpSecret);
        }
        return userRepository.saveAndFlush(u);
    }

    private void linkClinic(UserAccount u, Clinic c, SystemRole role) {
        ClinicMembership cm = new ClinicMembership();
        cm.setUser(u);
        cm.setClinic(c);
        cm.setRoleInClinic(role);
        membershipRepository.saveAndFlush(cm);
    }

    private String loginDirect(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String loginWith2fa(String email, String password, String totpSecret) throws Exception {
        MvcResult step1 = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TWO_FACTOR_REQUIRED"))
                .andReturn();
        String challengeToken = objectMapper.readTree(step1.getResponse().getContentAsString())
                .get("challengeToken").asText();
        String code = totpService.currentTotpCode(totpSecret);

        MvcResult step2 = mockMvc.perform(post("/api/v1/auth/verify-2fa")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challengeToken\":\"" + challengeToken + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUTHENTICATED"))
                .andReturn();
        return objectMapper.readTree(step2.getResponse().getContentAsString()).get("accessToken").asText();
    }
}
