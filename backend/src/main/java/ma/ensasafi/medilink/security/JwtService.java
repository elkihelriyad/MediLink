package ma.ensasafi.medilink.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import ma.ensasafi.medilink.common.CryptoService;
import ma.ensasafi.medilink.domain.entity.UserAccount;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Component
public class JwtService {

    private final SecretKey signingKey;
    private final int accessTokenMinutes;
    private final int refreshTokenDays;

    public JwtService(
            @Value("${medilink.security.jwt-secret}") String secret,
            @Value("${medilink.security.access-token-minutes:30}") int accessTokenMinutes,
            @Value("${medilink.security.refresh-token-days:7}") int refreshTokenDays) {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            keyBytes = CryptoService.sha256Hex(secret).getBytes(StandardCharsets.UTF_8);
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.accessTokenMinutes = accessTokenMinutes;
        this.refreshTokenDays = refreshTokenDays;
    }

    public String issueAccessToken(UserAccount user, Collection<UUID> clinicIds, UUID sessionId) {
        Instant now = Instant.now();
        List<String> clinics = clinicIds == null ? List.of()
                : clinicIds.stream().map(UUID::toString).toList();

        return Jwts.builder()
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("name", user.getFullName())
                .claim("role", user.getPrimaryRole().name())
                .claim("clinics", clinics)
                .claim("sid", sessionId != null ? sessionId.toString() : "")
                .claim("typ", "ACCESS")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessTokenMinutes, ChronoUnit.MINUTES)))
                .signWith(signingKey)
                .compact();
    }

    public String issueTwoFactorChallengeToken(UserAccount user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("typ", "2FA_CHALLENGE")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(5, ChronoUnit.MINUTES)))
                .signWith(signingKey)
                .compact();
    }

    public Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public int getRefreshTokenDays() {
        return refreshTokenDays;
    }

    public Set<UUID> extractClinicIds(Claims claims) {
        Object raw = claims.get("clinics");
        if (raw instanceof Collection<?> list) {
            return list.stream()
                    .map(Object::toString)
                    .map(UUID::fromString)
                    .collect(Collectors.toSet());
        }
        return Set.of();
    }
}
