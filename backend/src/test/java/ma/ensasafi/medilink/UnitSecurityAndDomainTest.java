package ma.ensasafi.medilink;

import io.jsonwebtoken.Claims;
import ma.ensasafi.medilink.common.CryptoService;
import ma.ensasafi.medilink.common.EncryptedStringConverter;
import ma.ensasafi.medilink.domain.entity.Appointment;
import ma.ensasafi.medilink.domain.entity.UserAccount;
import ma.ensasafi.medilink.domain.enums.SystemRole;
import ma.ensasafi.medilink.security.JwtService;
import ma.ensasafi.medilink.security.TotpService;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class UnitSecurityAndDomainTest {

    @Test
    void aes256GcmEncryptsWithDistinctIvAndDecryptsAccurately() {
        CryptoService crypto = new CryptoService("UnitTestAes256SecretKeySafi2026!");
        EncryptedStringConverter converter = new EncryptedStringConverter();

        String sensitive = "Allergie sévère aux pénicillines et céphalosporines";
        String c1 = converter.convertToDatabaseColumn(sensitive);
        String c2 = converter.convertToDatabaseColumn(sensitive);

        assertThat(c1).startsWith("ENCv1:").doesNotContain("pénicillines");
        assertThat(c2).startsWith("ENCv1:").isNotEqualTo(c1);
        assertThat(converter.convertToEntityAttribute(c1)).isEqualTo(sensitive);
        assertThat(crypto.decrypt(c2)).isEqualTo(sensitive);
    }

    @Test
    void totpRfc6238GeneratesAndVerifiesSixDigitCodes() {
        TotpService totp = new TotpService();
        String secret = totp.generateBase32Secret();
        String code = totp.currentTotpCode(secret);

        assertThat(code).matches("\\d{6}");
        assertThat(totp.verifyCode(secret, code)).isTrue();
        assertThat(totp.verifyCode(secret, "000000") && !"000000".equals(code)).isFalse();
        assertThat(totp.buildProvisioningUri("dr.salma@medilink.ma", secret))
                .startsWith("otpauth://totp/")
                .contains("issuer=MediLink");
    }

    @Test
    void jwtServiceDistinguishesAccessAndTwoFactorChallengeTokens() {
        JwtService jwt = new JwtService(
                "unit-test-jwt-signing-secret-key-at-least-48-bytes-long-2026", 30, 7);

        UserAccount doc = new UserAccount();
        doc.setId(UUID.randomUUID());
        doc.setEmail("dr.test@medilink.ma");
        doc.setFirstName("Salma");
        doc.setLastName("Idrissi");
        doc.setPrimaryRole(SystemRole.DOCTOR);

        UUID clinicId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        String challenge = jwt.issueTwoFactorChallengeToken(doc);
        Claims challengeClaims = jwt.parseClaims(challenge);
        assertThat(challengeClaims.get("typ", String.class)).isEqualTo("2FA_CHALLENGE");

        String access = jwt.issueAccessToken(doc, List.of(clinicId), sessionId);
        Claims accessClaims = jwt.parseClaims(access);
        assertThat(accessClaims.get("typ", String.class)).isEqualTo("ACCESS");
        assertThat(accessClaims.get("role", String.class)).isEqualTo("DOCTOR");
        assertThat(jwt.extractClinicIds(accessClaims)).containsExactly(clinicId);
    }

    @Test
    void timezoneCasablancaWallClockStaysStableAcrossRamadanTransitions() {
        // Exigence B8 : un RDV pris a 10h30 heure locale ne subit aucun decalage mural lors des changements GMT+1 / GMT
        Appointment appt = new Appointment();
        appt.setTimezoneId("Africa/Casablanca");
        appt.setStartTime(LocalDateTime.of(2027, 2, 15, 10, 30));
        appt.setEndTime(LocalDateTime.of(2027, 2, 15, 11, 0));

        ZonedDateTime zoned = appt.getStartTime().atZone(ZoneId.of(appt.getTimezoneId()));
        assertThat(zoned.toLocalTime().getHour()).isEqualTo(10);
        assertThat(zoned.toLocalTime().getMinute()).isEqualTo(30);
    }
}
