package ma.ensasafi.medilink.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import ma.ensasafi.medilink.security.AuthenticatedUser;
import ma.ensasafi.medilink.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(
            @Valid @RequestBody AuthService.RegisterRequest req,
            HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.registerPatient(req, http.getRemoteAddr()));
    }

    @PostMapping("/verify-otp")
    public Map<String, Object> verifyOtp(
            @Valid @RequestBody AuthService.VerifyOtpRequest req,
            HttpServletRequest http) {
        return authService.verifyRegistrationOtp(req, http.getRemoteAddr(), http.getHeader("User-Agent"));
    }

    @PostMapping("/resend-otp")
    public Map<String, Object> resendOtp(
            @Valid @RequestBody AuthService.ResendOtpRequest req,
            HttpServletRequest http) {
        return authService.resendRegistrationOtp(req, http.getRemoteAddr());
    }

    @PostMapping("/login")
    public Map<String, Object> login(
            @Valid @RequestBody AuthService.LoginRequest req,
            HttpServletRequest http) {
        return authService.login(req, http.getRemoteAddr(), http.getHeader("User-Agent"));
    }

    @PostMapping("/verify-2fa")
    public Map<String, Object> verify2fa(
            @Valid @RequestBody AuthService.Verify2faRequest req,
            HttpServletRequest http) {
        return authService.verifyTwoFactor(req, http.getRemoteAddr(), http.getHeader("User-Agent"));
    }

    @PostMapping("/refresh")
    public Map<String, Object> refresh(
            @Valid @RequestBody AuthService.RefreshRequest req,
            HttpServletRequest http) {
        return authService.refresh(req, http.getRemoteAddr());
    }

    @PostMapping("/pkce/authorize")
    public Map<String, String> pkceAuthorize(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody AuthService.PkceAuthorizeRequest req) {
        return authService.issuePkceCode(actor, req);
    }

    @PostMapping("/pkce/token")
    public Map<String, Object> pkceToken(
            @Valid @RequestBody AuthService.PkceTokenRequest req,
            HttpServletRequest http) {
        return authService.exchangePkceCode(req, http.getRemoteAddr(), http.getHeader("User-Agent"));
    }

    @GetMapping("/me")
    public Map<String, Object> me(@AuthenticationPrincipal AuthenticatedUser actor) {
        return authService.getCurrentProfile(actor);
    }

    @PostMapping("/2fa/setup")
    public Map<String, Object> setup2fa(@AuthenticationPrincipal AuthenticatedUser actor) {
        return authService.setupTotpForCurrentUser(actor);
    }

    @GetMapping("/sessions")
    public List<Map<String, Object>> listSessions(@AuthenticationPrincipal AuthenticatedUser actor) {
        return authService.listSessions(actor);
    }

    @DeleteMapping("/sessions/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeSession(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID sessionId,
            HttpServletRequest http) {
        authService.revokeSession(actor, sessionId, http.getRemoteAddr());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(
            @AuthenticationPrincipal AuthenticatedUser actor,
            HttpServletRequest http) {
        if (actor != null && actor.sessionId() != null) {
            authService.revokeSession(actor, actor.sessionId(), http.getRemoteAddr());
        }
    }

    @PostMapping("/password-recovery/request")
    public Map<String, Object> requestPasswordReset(@Valid @RequestBody AuthService.PasswordResetRequest req) {
        return authService.requestPasswordReset(req);
    }

    @PostMapping("/password-recovery/confirm")
    public Map<String, String> confirmPasswordReset(
            @Valid @RequestBody AuthService.PasswordResetConfirmRequest req,
            HttpServletRequest http) {
        return authService.confirmPasswordReset(req, http.getRemoteAddr());
    }
}
