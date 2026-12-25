package ma.ensasafi.medilink.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import ma.ensasafi.medilink.security.AuthenticatedUser;
import ma.ensasafi.medilink.service.TeleconsultationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/teleconsultations")
public class TeleconsultationController {

    private final TeleconsultationService teleconsultationService;
    private static final String PROBE_PAYLOAD = "M".repeat(16_384);

    public TeleconsultationController(TeleconsultationService teleconsultationService) {
        this.teleconsultationService = teleconsultationService;
    }

    @GetMapping("/network-probe")
    public Map<String, Object> networkProbe() {
        return Map.of(
                "serverTimestamp", Instant.now().toEpochMilli(),
                "bytes", PROBE_PAYLOAD.length(),
                "sample", PROBE_PAYLOAD
        );
    }

    @GetMapping("/waiting-queue")
    public List<Map<String, Object>> doctorWaitingQueue(@AuthenticationPrincipal AuthenticatedUser actor) {
        return teleconsultationService.listDoctorWaitingQueue(actor);
    }

    @GetMapping("/{appointmentId}")
    public Map<String, Object> enterSession(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID appointmentId,
            HttpServletRequest http) {
        return teleconsultationService.getOrInitSession(actor, appointmentId, http.getRemoteAddr());
    }

    @PostMapping("/{appointmentId}/join-waiting-room")
    public Map<String, Object> joinWaitingRoom(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID appointmentId,
            HttpServletRequest http) {
        return teleconsultationService.joinWaitingRoom(actor, appointmentId, http.getRemoteAddr());
    }

    @PostMapping("/{appointmentId}/leave-waiting-room")
    public Map<String, Object> leaveWaitingRoom(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID appointmentId) {
        return teleconsultationService.leaveWaitingRoom(actor, appointmentId);
    }

    @PostMapping("/{appointmentId}/start")
    public Map<String, Object> startCall(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID appointmentId,
            HttpServletRequest http) {
        return teleconsultationService.admitAndStartCall(actor, appointmentId, http.getRemoteAddr());
    }

    @PostMapping("/{appointmentId}/end")
    public Map<String, Object> endCall(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID appointmentId,
            HttpServletRequest http) {
        return teleconsultationService.endCall(actor, appointmentId, http.getRemoteAddr());
    }

    @GetMapping("/{appointmentId}/messages")
    public List<Map<String, Object>> listMessages(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID appointmentId) {
        return teleconsultationService.listChatMessages(actor, appointmentId);
    }

    @PostMapping("/{appointmentId}/messages")
    public Map<String, Object> sendMessage(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID appointmentId,
            @Valid @RequestBody TeleconsultationService.SendChatRequest req) {
        return teleconsultationService.appendChatMessage(actor, appointmentId, req);
    }

    @PostMapping("/{appointmentId}/guest-consent")
    public Map<String, Object> setGuestConsent(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID appointmentId,
            @RequestParam boolean consented) {
        return teleconsultationService.grantPatientConsentForGuest(actor, appointmentId, consented);
    }

    @PostMapping("/{appointmentId}/guest-invite")
    public Map<String, Object> createGuestInvite(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID appointmentId,
            @Valid @RequestBody TeleconsultationService.GuestInviteRequest req) {
        return teleconsultationService.generateOneTimeGuestLink(actor, appointmentId, req);
    }

    @PostMapping("/{appointmentId}/incident")
    public Map<String, Object> reportIncident(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID appointmentId,
            @Valid @RequestBody TeleconsultationService.IncidentReportRequest req) {
        return teleconsultationService.recordIncidentOrAudioFallback(actor, appointmentId, req);
    }
}
