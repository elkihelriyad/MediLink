package ma.ensasafi.medilink.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import ma.ensasafi.medilink.audit.AuditService;
import ma.ensasafi.medilink.common.ApiException;
import ma.ensasafi.medilink.domain.enums.SystemRole;
import ma.ensasafi.medilink.security.AuthenticatedUser;
import ma.ensasafi.medilink.service.AdminAndAnalyticsService;
import ma.ensasafi.medilink.service.BillingAndNotificationService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class BillingAndAdminController {

    private final BillingAndNotificationService billingService;
    private final AdminAndAnalyticsService adminService;
    private final AuditService auditService;

    public BillingAndAdminController(
            BillingAndNotificationService billingService,
            AdminAndAnalyticsService adminService,
            AuditService auditService) {
        this.billingService = billingService;
        this.adminService = adminService;
        this.auditService = auditService;
    }

    @GetMapping("/payments/quote/{appointmentId}")
    public Map<String, Object> paymentQuote(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID appointmentId) {
        return billingService.getPaymentQuote(actor, appointmentId);
    }

    @PostMapping("/payments/checkout")
    public Map<String, Object> checkout(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody BillingAndNotificationService.SimulatedCheckoutRequest req,
            HttpServletRequest http) {
        return billingService.processSimulatedCheckout(actor, req, http.getRemoteAddr());
    }

    @PostMapping("/payments/{id}/refund")
    public Map<String, Object> refund(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id,
            @Valid @RequestBody BillingAndNotificationService.RefundRequest req,
            HttpServletRequest http) {
        return billingService.refundTransaction(actor, id, req, http.getRemoteAddr());
    }

    @GetMapping("/payments")
    public List<Map<String, Object>> listTransactions(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) UUID clinicId) {
        return billingService.listTransactions(actor, clinicId);
    }

    @GetMapping("/payments/{id}/receipt-pdf")
    public ResponseEntity<byte[]> downloadReceipt(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String accept,
            @PathVariable UUID id) {
        byte[] pdf = billingService.downloadInvoicePdf(actor, id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        if (!MediaType.APPLICATION_PDF_VALUE.equals(accept)) {
            headers.setContentDisposition(ContentDisposition.attachment().filename("facture-" + id + ".pdf").build());
        }
        return new ResponseEntity<>(pdf, headers, HttpStatus.OK);
    }

    @GetMapping("/notifications")
    public List<Map<String, Object>> myNotifications(@AuthenticationPrincipal AuthenticatedUser actor) {
        return billingService.listMyNotifications(actor);
    }

    @PatchMapping("/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID id) {
        billingService.markNotificationRead(actor, id);
    }

    @GetMapping("/notification-templates")
    public List<Map<String, Object>> listTemplates(@RequestParam(required = false) UUID clinicId) {
        return billingService.listTemplates(clinicId);
    }

    @PostMapping("/notification-templates")
    public Map<String, Object> upsertTemplate(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody BillingAndNotificationService.UpsertTemplateRequest req) {
        return billingService.upsertTemplate(actor, req);
    }

    @PostMapping("/appointments/{id}/send-reminder")
    public Map<String, Object> sendReminder(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id) {
        return billingService.triggerManualReminder(actor, id);
    }

    @GetMapping("/admin/analytics")
    public Map<String, Object> analytics(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) UUID clinicId) {
        return adminService.computeRealAnalytics(actor, clinicId);
    }

    @PostMapping("/admin/clinics")
    public ResponseEntity<Map<String, Object>> createClinic(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody AdminAndAnalyticsService.CreateClinicRequest req,
            HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(adminService.createClinic(actor, req, http.getRemoteAddr()));
    }

    @GetMapping("/admin/staff")
    public List<Map<String, Object>> listStaff(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) UUID clinicId) {
        return adminService.listClinicStaff(actor, clinicId);
    }

    @PostMapping("/admin/staff")
    public ResponseEntity<Map<String, Object>> createStaff(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody AdminAndAnalyticsService.CreateStaffMemberRequest req,
            HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(adminService.createStaffMember(actor, req, http.getRemoteAddr()));
    }

    @PostMapping("/admin/acts")
    public ResponseEntity<Map<String, Object>> createAct(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody AdminAndAnalyticsService.CreateMedicalActRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(adminService.createMedicalAct(actor, req));
    }

    @GetMapping("/admin/audit-logs")
    public List<Map<String, Object>> listAuditLogs(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) UUID clinicId) {
        return adminService.listAuditLogs(actor, clinicId);
    }

    @GetMapping("/admin/audit/verify-chain")
    public Map<String, Object> verifyAuditChain(@AuthenticationPrincipal AuthenticatedUser actor) {
        if (actor.primaryRole() != SystemRole.CLINIC_ADMIN && actor.primaryRole() != SystemRole.SUPER_ADMIN) {
            throw ApiException.forbidden("Vérification de la chaîne réservée aux administrateurs.");
        }
        return auditService.verifyChainIntegrity();
    }
}
