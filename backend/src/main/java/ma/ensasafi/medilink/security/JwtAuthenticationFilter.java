package ma.ensasafi.medilink.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.ensasafi.medilink.domain.entity.UserSession;
import ma.ensasafi.medilink.domain.enums.SystemRole;
import ma.ensasafi.medilink.domain.repository.UserSessionRepository;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserSessionRepository userSessionRepository;

    public JwtAuthenticationFilter(JwtService jwtService, UserSessionRepository userSessionRepository) {
        this.jwtService = jwtService;
        this.userSessionRepository = userSessionRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            try {
                Claims claims = jwtService.parseClaims(token);
                if ("ACCESS".equals(claims.get("typ", String.class))) {
                    UUID userId = UUID.fromString(claims.getSubject());
                    String sidStr = claims.get("sid", String.class);
                    UUID sessionId = (sidStr != null && !sidStr.isBlank()) ? UUID.fromString(sidStr) : null;

                    boolean sessionValid = true;
                    if (sessionId != null) {
                        sessionValid = userSessionRepository.findById(sessionId)
                                .filter(s -> !s.isRevoked() && s.getExpiresAt().isAfter(Instant.now()))
                                .isPresent();
                    }

                    if (sessionValid) {
                        SystemRole role = SystemRole.valueOf(claims.get("role", String.class));
                        Set<UUID> clinicIds = jwtService.extractClinicIds(claims);
                        AuthenticatedUser principal = new AuthenticatedUser(
                                userId,
                                claims.get("email", String.class),
                                claims.get("name", String.class),
                                role,
                                clinicIds,
                                sessionId
                        );
                        var auth = new UsernamePasswordAuthenticationToken(
                                principal,
                                null,
                                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))
                        );
                        SecurityContextHolder.getContext().setAuthentication(auth);
                    }
                }
            } catch (Exception ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }
}
