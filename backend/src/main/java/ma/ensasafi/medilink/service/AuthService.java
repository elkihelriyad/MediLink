package ma.ensasafi.medilink.service;

import io.jsonwebtoken.Claims;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import ma.ensasafi.medilink.audit.AuditService;
import ma.ensasafi.medilink.common.ApiException;
import ma.ensasafi.medilink.common.CryptoService;
import ma.ensasafi.medilink.domain.entity.*;
import ma.ensasafi.medilink.domain.enums.SystemRole;
import ma.ensasafi.medilink.domain.repository.*;
import ma.ensasafi.medilink.security.AuthenticatedUser;
import ma.ensasafi.medilink.security.JwtService;
import ma.ensasafi.medilink.security.TotpService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AuthService {

    public record RegisterRequest(
            @NotBlank @Email String email,
            String phone,
            @NotBlank @Size(min = 8, max = 100) String password,
            @NotBlank String firstName,
            @NotBlank String lastName,
            LocalDate birthDate,
            boolean consentAccepted,
            String policyVersion
    ) {}

    public record VerifyOtpRequest(@NotBlank @Email String email, @NotBlank String otpCode) {}
    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}
    public record Verify2faRequest(@NotBlank String challengeToken, @NotBlank String code) {}
    public record RefreshRequest(@NotBlank String refreshToken) {}
    public record PasswordResetRequest(@NotBlank @Email String email) {}
    public record PasswordResetConfirmRequest(
            @NotBlank @Email String email,
            @NotBlank String otpCode,
            @NotBlank @Size(min = 8, max = 100) String newPassword
    ) {}
    public record PkceAuthorizeRequest(@NotBlank String codeChallenge, String codeChallengeMethod) {}
    public record PkceTokenRequest(@NotBlank String authorizationCode, @NotBlank String codeVerifier) {}

    private record PkceGrant(UUID userId, String codeChallenge, Instant expiresAt) {}

    private final UserAccountRepository userRepository;
    private final ClinicMembershipRepository membershipRepository;
    private final DoctorProfileRepository doctorProfileRepository;
    private final UserSessionRepository sessionRepository;
    private final PatientConsentRepository consentRepository;
    private final NotificationRepository notificationRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TotpService totpService;
    private final AuditService auditService;
    private final JavaMailSender mailSender;
    private final boolean demoHintEnabled;
    private final SecureRandom secureRandom = new SecureRandom();
    private final Map<String, PkceGrant> pkceGrants = new ConcurrentHashMap<>();

    public AuthService(
            UserAccountRepository userRepository,
            ClinicMembershipRepository membershipRepository,
            DoctorProfileRepository doctorProfileRepository,
            UserSessionRepository sessionRepository,
            PatientConsentRepository consentRepository,
            NotificationRepository notificationRepository,
            MedicalRecordRepository medicalRecordRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            TotpService totpService,
            AuditService auditService,
            Optional<JavaMailSender> mailSender,
            @Value("${medilink.demo.seed-enabled:false}") boolean demoHintEnabled) {
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
        this.doctorProfileRepository = doctorProfileRepository;
        this.sessionRepository = sessionRepository;
        this.consentRepository = consentRepository;
        this.notificationRepository = notificationRepository;
        this.medicalRecordRepository = medicalRecordRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.totpService = totpService;
        this.auditService = auditService;
        this.mailSender = mailSender.orElse(null);
        this.demoHintEnabled = demoHintEnabled;
    }

    @Transactional
    public Map<String, Object> registerPatient(RegisterRequest req, String ipAddress) {
        if (!req.consentAccepted()) {
            throw ApiException.badRequest("CONSENT_REQUIRED",
                    "Le consentement explicite au traitement des données de santé (loi 09-08) est obligatoire.");
        }
        String normalizedEmail = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw ApiException.conflict("EMAIL_ALREADY_EXISTS", "Un compte existe déjà avec cette adresse e-mail.");
        }

        String otp = generateSixDigitCode();
        UserAccount user = new UserAccount();
        user.setEmail(normalizedEmail);
        user.setPhone(req.phone());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setFirstName(req.firstName().trim());
        user.setLastName(req.lastName().trim());
        user.setBirthDate(req.birthDate());
        user.setPrimaryRole(SystemRole.PATIENT);
        user.setEmailVerified(false);
        user.setOtpCodeHash(CryptoService.sha256Hex(otp));
        user.setOtpExpiresAt(Instant.now().plus(10, ChronoUnit.MINUTES));
        userRepository.save(user);

        PatientConsent consent = new PatientConsent();
        consent.setPatient(user);
        consent.setConsentType("DATA_PROCESSING_09_08");
        consent.setPolicyVersion(req.policyVersion() != null && !req.policyVersion().isBlank() ? req.policyVersion() : "v1.0-0908");
        consent.setGranted(true);
        consent.setIpAddress(ipAddress);
        consentRepository.save(consent);

        MedicalRecord record = new MedicalRecord();
        record.setPatient(user);
        medicalRecordRepository.save(record);

        sendSimulatedOrSmtpEmail(user.getEmail(), "Code de vérification MediLink",
                "Votre code de vérification à usage unique est : " + otp + " (valable 10 minutes).");

        auditService.record(null, null, user.getId(), "PATIENT_REGISTERED",
                "USER", user.getId().toString(), ipAddress,
                "Inscription patient initiée + consentement " + consent.getPolicyVersion(), false);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", "OTP_REQUIRED");
        out.put("email", user.getEmail());
        out.put("message", "Un code de vérification à 6 chiffres a été envoyé pour activer votre compte.");
        if (demoHintEnabled) {
            out.put("demoOtpHint", otp);
        }
        return out;
    }

    @Transactional
    public Map<String, Object> verifyRegistrationOtp(VerifyOtpRequest req, String ipAddress, String userAgent) {
        UserAccount user = userRepository.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> ApiException.notFound("Compte introuvable."));

        if (user.getOtpCodeHash() == null || user.getOtpExpiresAt() == null
                || user.getOtpExpiresAt().isBefore(Instant.now())
                || !user.getOtpCodeHash().equals(CryptoService.sha256Hex(req.otpCode().trim()))) {
            throw ApiException.badRequest("INVALID_OTP", "Code de vérification invalide ou expiré.");
        }

        user.setEmailVerified(true);
        user.setOtpCodeHash(null);
        user.setOtpExpiresAt(null);
        userRepository.save(user);

        return createAuthenticatedSessionResponse(user, ipAddress, userAgent);
    }

    @Transactional
    public Map<String, Object> login(LoginRequest req, String ipAddress, String userAgent) {
        UserAccount user = userRepository.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> ApiException.unauthorized("Identifiants incorrects."));

        if (!user.isActive() || user.getErasedAt() != null) {
            throw ApiException.forbidden("Ce compte est désactivé.");
        }

        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            auditService.record(null, null, null, "LOGIN_FAILED",
                    "USER", user.getId().toString(), ipAddress, "Mot de passe invalide pour " + user.getEmail(), false);
            throw ApiException.unauthorized("Identifiants incorrects.");
        }

        if (!user.isEmailVerified()) {
            String otp = generateSixDigitCode();
            user.setOtpCodeHash(CryptoService.sha256Hex(otp));
            user.setOtpExpiresAt(Instant.now().plus(10, ChronoUnit.MINUTES));
            userRepository.save(user);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("status", "OTP_REQUIRED");
            out.put("email", user.getEmail());
            out.put("message", "Veuillez confirmer votre adresse e-mail avec le code à usage unique.");
            if (demoHintEnabled) out.put("demoOtpHint", otp);
            return out;
        }

        // Exigence A2 : 2FA obligatoire pour medecins et administrateurs (ou si active sur le compte)
        if (user.getPrimaryRole().requiresMandatory2fa() || user.isTwoFactorEnabled()) {
            if (user.getTotpSecret() == null || user.getTotpSecret().isBlank()) {
                user.setTotpSecret(totpService.generateBase32Secret());
                user.setTwoFactorEnabled(true);
            }
            String smsFallbackOtp = generateSixDigitCode();
            user.setOtpCodeHash(CryptoService.sha256Hex(smsFallbackOtp));
            user.setOtpExpiresAt(Instant.now().plus(5, ChronoUnit.MINUTES));
            userRepository.save(user);

            sendSimulatedOrSmtpEmail(user.getEmail(), "Code de double authentification MediLink",
                    "Code de vérification 2FA : " + smsFallbackOtp + " (ou utilisez votre application TOTP).");

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("status", "TWO_FACTOR_REQUIRED");
            out.put("challengeToken", jwtService.issueTwoFactorChallengeToken(user));
            out.put("message", "Authentification à deux facteurs requise (application TOTP ou code SMS/e-mail).");
            if (demoHintEnabled) {
                out.put("demoOtpHint", totpService.currentTotpCode(user.getTotpSecret()));
                out.put("totpSecretManual", user.getTotpSecret());
                out.put("totpProvisioningUri", totpService.buildProvisioningUri(user.getEmail(), user.getTotpSecret()));
            }
            return out;
        }

        return createAuthenticatedSessionResponse(user, ipAddress, userAgent);
    }

    @Transactional
    public Map<String, Object> verifyTwoFactor(Verify2faRequest req, String ipAddress, String userAgent) {
        Claims claims;
        try {
            claims = jwtService.parseClaims(req.challengeToken());
        } catch (Exception e) {
            throw ApiException.unauthorized("Jeton de défi 2FA expiré ou invalide.");
        }
        if (!"2FA_CHALLENGE".equals(claims.get("typ", String.class))) {
            throw ApiException.unauthorized("Type de jeton invalide pour la vérification 2FA.");
        }
        UUID userId = UUID.fromString(claims.getSubject());
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.unauthorized("Utilisateur introuvable."));

        String code = req.code().trim();
        boolean totpOk = totpService.verifyCode(user.getTotpSecret(), code);
        boolean otpOk = user.getOtpCodeHash() != null
                && user.getOtpExpiresAt() != null
                && user.getOtpExpiresAt().isAfter(Instant.now())
                && user.getOtpCodeHash().equals(CryptoService.sha256Hex(code));

        if (!totpOk && !otpOk) {
            auditService.record(null, null, null, "TWO_FACTOR_FAILED",
                    "USER", user.getId().toString(), ipAddress, "Code 2FA invalide", true);
            throw ApiException.unauthorized("Code de double authentification invalide.");
        }

        user.setTwoFactorEnabled(true);
        user.setOtpCodeHash(null);
        user.setOtpExpiresAt(null);
        userRepository.save(user);

        return createAuthenticatedSessionResponse(user, ipAddress, userAgent);
    }

    @Transactional
    public Map<String, Object> refresh(RefreshRequest req, String ipAddress) {
        String hash = CryptoService.sha256Hex(req.refreshToken().trim());
        UserSession session = sessionRepository.findByRefreshTokenHashAndRevokedFalse(hash)
                .orElseThrow(() -> ApiException.unauthorized("Session expirée ou révoquée."));

        if (session.getExpiresAt().isBefore(Instant.now())) {
            session.setRevoked(true);
            sessionRepository.save(session);
            throw ApiException.unauthorized("Jeton de rafraîchissement expiré.");
        }

        String newRawRefresh = UUID.randomUUID() + "-" + UUID.randomUUID();
        session.setRefreshTokenHash(CryptoService.sha256Hex(newRawRefresh));
        session.setLastActiveAt(Instant.now());
        sessionRepository.save(session);

        UserAccount user = session.getUser();
        List<ClinicMembership> memberships = membershipRepository.findByUserIdAndActiveTrue(user.getId());
        List<UUID> clinicIds = memberships.stream().map(m -> m.getClinic().getId()).toList();
        String accessToken = jwtService.issueAccessToken(user, clinicIds, session.getId());

        return Map.of(
                "status", "AUTHENTICATED",
                "accessToken", accessToken,
                "refreshToken", newRawRefresh,
                "user", toUserProfileDto(user, memberships)
        );
    }

    @Transactional
    public Map<String, String> issuePkceCode(AuthenticatedUser actor, PkceAuthorizeRequest req) {
        String code = UUID.randomUUID().toString().replace("-", "");
        pkceGrants.put(code, new PkceGrant(actor.userId(), req.codeChallenge(), Instant.now().plus(2, ChronoUnit.MINUTES)));
        return Map.of("authorizationCode", code, "codeChallengeMethod", "S256");
    }

    @Transactional
    public Map<String, Object> exchangePkceCode(PkceTokenRequest req, String ipAddress, String userAgent) {
        PkceGrant grant = pkceGrants.remove(req.authorizationCode());
        if (grant == null || grant.expiresAt().isBefore(Instant.now())) {
            throw ApiException.unauthorized("Code d'autorisation PKCE invalide ou expiré.");
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(req.codeVerifier().getBytes(StandardCharsets.US_ASCII));
            String computedChallenge = Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
            if (!computedChallenge.equals(grant.codeChallenge())) {
                throw ApiException.unauthorized("Échec de la vérification PKCE S256.");
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw ApiException.badRequest("PKCE_ERROR", "Vérificateur PKCE invalide.");
        }
        UserAccount user = userRepository.findById(grant.userId())
                .orElseThrow(() -> ApiException.unauthorized("Utilisateur introuvable."));
        return createAuthenticatedSessionResponse(user, ipAddress, userAgent);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listSessions(AuthenticatedUser actor) {
        return sessionRepository.findByUserIdOrderByLastActiveAtDesc(actor.userId())
                .stream()
                .map(s -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", s.getId());
                    m.put("ipAddress", s.getIpAddress());
                    m.put("deviceLabel", s.getDeviceLabel());
                    m.put("unusualLogin", s.isUnusualLogin());
                    m.put("revoked", s.isRevoked());
                    m.put("current", s.getId().equals(actor.sessionId()));
                    m.put("lastActiveAt", s.getLastActiveAt());
                    m.put("createdAt", s.getCreatedAt());
                    return m;
                })
                .toList();
    }

    @Transactional
    public void revokeSession(AuthenticatedUser actor, UUID sessionId, String ipAddress) {
        UserSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> ApiException.notFound("Session introuvable."));
        if (!session.getUser().getId().equals(actor.userId())) {
            throw ApiException.forbidden("Vous ne pouvez révoquer que vos propres sessions.");
        }
        session.setRevoked(true);
        sessionRepository.save(session);
        auditService.record(actor, null, null, "SESSION_REVOKED",
                "SESSION", sessionId.toString(), ipAddress, "Déconnexion à distance d'une session", false);
    }

    @Transactional
    public Map<String, Object> requestPasswordReset(PasswordResetRequest req) {
        String otp = generateSixDigitCode();
        userRepository.findByEmailIgnoreCase(req.email().trim()).ifPresent(user -> {
            user.setOtpCodeHash(CryptoService.sha256Hex(otp));
            user.setOtpExpiresAt(Instant.now().plus(15, ChronoUnit.MINUTES));
            userRepository.save(user);
            sendSimulatedOrSmtpEmail(user.getEmail(), "Récupération de compte MediLink",
                    "Votre code de réinitialisation de mot de passe est : " + otp);
        });
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("message", "Si un compte correspond à cette adresse, un code de réinitialisation vient d'être envoyé.");
        if (demoHintEnabled) {
            out.put("demoOtpHint", otp);
        }
        return out;
    }

    @Transactional
    public Map<String, String> confirmPasswordReset(PasswordResetConfirmRequest req, String ipAddress) {
        UserAccount user = userRepository.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> ApiException.badRequest("INVALID_RESET_CODE", "Code invalide ou expiré."));
        if (user.getOtpCodeHash() == null || user.getOtpExpiresAt() == null
                || user.getOtpExpiresAt().isBefore(Instant.now())
                || !user.getOtpCodeHash().equals(CryptoService.sha256Hex(req.otpCode().trim()))) {
            throw ApiException.badRequest("INVALID_RESET_CODE", "Code de récupération invalide ou expiré.");
        }
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        user.setOtpCodeHash(null);
        user.setOtpExpiresAt(null);
        userRepository.save(user);

        // Revoquer les anciennes sessions par securite
        for (UserSession s : sessionRepository.findByUserIdOrderByLastActiveAtDesc(user.getId())) {
            s.setRevoked(true);
            sessionRepository.save(s);
        }

        auditService.record(null, null, null, "PASSWORD_RESET_COMPLETED",
                "USER", user.getId().toString(), ipAddress, "Mot de passe réinitialisé et sessions révoquées", false);
        return Map.of("message", "Votre mot de passe a été mis à jour. Vous pouvez maintenant vous connecter.");
    }

    @Transactional
    public Map<String, Object> setupTotpForCurrentUser(AuthenticatedUser actor) {
        UserAccount user = userRepository.findById(actor.userId())
                .orElseThrow(() -> ApiException.notFound("Utilisateur introuvable."));
        if (user.getTotpSecret() == null || user.getTotpSecret().isBlank()) {
            user.setTotpSecret(totpService.generateBase32Secret());
        }
        user.setTwoFactorEnabled(true);
        userRepository.save(user);
        return Map.of(
                "twoFactorEnabled", true,
                "totpSecretManual", user.getTotpSecret(),
                "totpProvisioningUri", totpService.buildProvisioningUri(user.getEmail(), user.getTotpSecret())
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getCurrentProfile(AuthenticatedUser actor) {
        UserAccount user = userRepository.findById(actor.userId())
                .orElseThrow(() -> ApiException.notFound("Utilisateur introuvable."));
        List<ClinicMembership> memberships = membershipRepository.findByUserIdAndActiveTrue(user.getId());
        return toUserProfileDto(user, memberships);
    }

    private Map<String, Object> createAuthenticatedSessionResponse(UserAccount user, String ipAddress, String userAgent) {
        List<UserSession> existingSessions = sessionRepository.findByUserIdOrderByLastActiveAtDesc(user.getId());
        boolean knownIp = existingSessions.isEmpty() || sessionRepository.existsByUserIdAndIpAddress(user.getId(), ipAddress);
        boolean unusual = !knownIp;

        String rawRefresh = UUID.randomUUID() + "-" + UUID.randomUUID();
        UserSession session = new UserSession();
        session.setUser(user);
        session.setRefreshTokenHash(CryptoService.sha256Hex(rawRefresh));
        session.setIpAddress(ipAddress);
        session.setUserAgent(userAgent != null && userAgent.length() > 280 ? userAgent.substring(0, 280) : userAgent);
        session.setDeviceLabel(summarizeDevice(userAgent));
        session.setUnusualLogin(unusual);
        session.setExpiresAt(Instant.now().plus(jwtService.getRefreshTokenDays(), ChronoUnit.DAYS));
        sessionRepository.save(session);

        if (unusual) {
            Notification alert = new Notification();
            alert.setRecipient(user);
            alert.setChannel("WEB");
            alert.setCategory("SECURITY_ALERT");
            alert.setTitle("Nouvelle connexion détectée");
            alert.setContent("Une connexion depuis une nouvelle adresse IP (" + ipAddress + ") a été enregistrée sur votre compte.");
            alert.setActionUrl("/parametres");
            notificationRepository.save(alert);
        }

        List<ClinicMembership> memberships = membershipRepository.findByUserIdAndActiveTrue(user.getId());
        List<UUID> clinicIds = memberships.stream().map(m -> m.getClinic().getId()).toList();
        String accessToken = jwtService.issueAccessToken(user, clinicIds, session.getId());

        AuthenticatedUser actor = new AuthenticatedUser(user.getId(), user.getEmail(), user.getFullName(),
                user.getPrimaryRole(), new HashSet<>(clinicIds), session.getId());
        auditService.record(actor, clinicIds.isEmpty() ? null : clinicIds.get(0), null,
                "LOGIN_SUCCESS", "SESSION", session.getId().toString(), ipAddress,
                unusual ? "Connexion réussie (nouvelle adresse IP détectée)" : "Connexion réussie", unusual);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", "AUTHENTICATED");
        out.put("accessToken", accessToken);
        out.put("refreshToken", rawRefresh);
        out.put("user", toUserProfileDto(user, memberships));
        return out;
    }

    public Map<String, Object> toUserProfileDto(UserAccount user, List<ClinicMembership> memberships) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", user.getId());
        dto.put("email", user.getEmail());
        dto.put("phone", user.getPhone());
        dto.put("firstName", user.getFirstName());
        dto.put("lastName", user.getLastName());
        dto.put("cinOrIdentifier", user.getCinOrIdentifier());
        dto.put("birthDate", user.getBirthDate());
        dto.put("primaryRole", user.getPrimaryRole().name());
        dto.put("emailVerified", user.isEmailVerified());
        dto.put("twoFactorEnabled", user.isTwoFactorEnabled());
        dto.put("notifyEmail", user.isNotifyEmail());
        dto.put("notifySms", user.isNotifySms());
        dto.put("notifyWeb", user.isNotifyWeb());
        dto.put("preferredLanguage", user.getPreferredLanguage());
        doctorProfileRepository.findByUserId(user.getId())
                .ifPresent(doc -> dto.put("doctorId", doc.getId()));
        List<Map<String, Object>> clinicRoles = memberships.stream()
                .map(m -> Map.<String, Object>of(
                        "clinicId", m.getClinic().getId(),
                        "clinicCode", m.getClinic().getCode(),
                        "clinicName", m.getClinic().getName(),
                        "role", m.getRoleInClinic().name()
                ))
                .toList();
        dto.put("clinicMemberships", clinicRoles);
        return dto;
    }

    private String generateSixDigitCode() {
        return String.format("%06d", secureRandom.nextInt(1_000_000));
    }

    private String summarizeDevice(String ua) {
        if (ua == null || ua.isBlank()) return "Navigateur Web";
        if (ua.contains("Edg")) return "Microsoft Edge";
        if (ua.contains("Chrome")) return "Google Chrome";
        if (ua.contains("Firefox")) return "Mozilla Firefox";
        if (ua.contains("Safari")) return "Apple Safari";
        return "Poste Web";
    }

    private void sendSimulatedOrSmtpEmail(String to, String subject, String body) {
        if (mailSender == null) return;
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom("ne-pas-repondre@medilink.ma");
            msg.setTo(to);
            msg.setSubject(subject);
            msg.setText(body);
            mailSender.send(msg);
        } catch (Exception ignored) {
            // En mode hors-ligne / test unitaire sans Mailpit, la notification reste persistee
        }
    }
}
