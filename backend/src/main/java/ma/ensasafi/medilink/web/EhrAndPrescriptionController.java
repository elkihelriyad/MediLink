package ma.ensasafi.medilink.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import ma.ensasafi.medilink.security.AuthenticatedUser;
import ma.ensasafi.medilink.service.EhrAndPrescriptionService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class EhrAndPrescriptionController {

    private final EhrAndPrescriptionService ehrService;

    public EhrAndPrescriptionController(EhrAndPrescriptionService ehrService) {
        this.ehrService = ehrService;
    }

    @GetMapping("/ehr/patients/{patientId}")
    public Map<String, Object> getRecord(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID patientId,
            HttpServletRequest http) {
        return ehrService.getMedicalRecord(actor, patientId, http.getRemoteAddr());
    }

    @PutMapping("/ehr/patients/{patientId}")
    public Map<String, Object> updateRecord(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID patientId,
            @Valid @RequestBody EhrAndPrescriptionService.UpdateMedicalRecordRequest req,
            HttpServletRequest http) {
        return ehrService.updateMedicalRecordSummary(actor, patientId, req, http.getRemoteAddr());
    }

    @PostMapping("/ehr/patients/{patientId}/notes")
    public ResponseEntity<Map<String, Object>> addNote(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID patientId,
            @Valid @RequestBody EhrAndPrescriptionService.AddConsultationNoteRequest req,
            HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ehrService.addConsultationNote(actor, patientId, req, http.getRemoteAddr()));
    }

    @PostMapping("/ehr/patients/{patientId}/break-glass")
    public Map<String, Object> breakGlass(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID patientId,
            @Valid @RequestBody EhrAndPrescriptionService.BreakGlassRequest req,
            HttpServletRequest http) {
        return ehrService.triggerBreakGlassEmergencyAccess(actor, patientId, req, http.getRemoteAddr());
    }

    @PostMapping("/documents/upload")
    public ResponseEntity<Map<String, Object>> uploadDocument(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam UUID patientUserId,
            @RequestParam(required = false) UUID clinicId,
            @RequestParam(required = false) UUID appointmentId,
            @RequestParam(defaultValue = "ANALYSE") String category,
            @RequestParam String title,
            @RequestPart("file") MultipartFile file,
            HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ehrService.uploadMedicalDocument(
                        actor, patientUserId, clinicId, appointmentId, category, title, file, http.getRemoteAddr()));
    }

    @GetMapping("/documents/{documentId}/download")
    public ResponseEntity<byte[]> downloadDocument(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID documentId,
            HttpServletRequest http) {
        var dl = ehrService.downloadMedicalDocument(actor, documentId, http.getRemoteAddr());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(dl.mimeType()));
        headers.setContentDisposition(ContentDisposition.attachment().filename(dl.filename(), StandardCharsets.UTF_8).build());
        return new ResponseEntity<>(dl.bytes(), headers, HttpStatus.OK);
    }

    @GetMapping("/medications")
    public List<Map<String, Object>> searchMedications(@RequestParam(required = false) String q) {
        return ehrService.searchMedicationCatalog(q);
    }

    @PostMapping("/prescriptions/check-safety")
    public Map<String, Object> checkSafety(
            @RequestParam UUID patientUserId,
            @RequestBody List<EhrAndPrescriptionService.PrescriptionLineInput> lines) {
        List<String> alerts = ehrService.evaluatePrescriptionSafety(patientUserId, lines);
        return Map.of("alerts", alerts, "safe", alerts.isEmpty());
    }

    @GetMapping("/prescriptions")
    public List<Map<String, Object>> listPrescriptions(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) UUID patientUserId,
            HttpServletRequest http) {
        return ehrService.listPrescriptions(actor, patientUserId, http.getRemoteAddr());
    }

    @PostMapping("/prescriptions")
    public ResponseEntity<Map<String, Object>> createPrescription(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody EhrAndPrescriptionService.SavePrescriptionRequest req,
            HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ehrService.createPrescription(actor, req, http.getRemoteAddr()));
    }

    @PostMapping("/prescriptions/{id}/sign")
    public Map<String, Object> signPrescription(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id,
            HttpServletRequest http) {
        return ehrService.signDraftPrescription(actor, id, http.getRemoteAddr());
    }

    @PostMapping("/prescriptions/{id}/amend")
    public ResponseEntity<Map<String, Object>> amendPrescription(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id,
            @Valid @RequestBody EhrAndPrescriptionService.SavePrescriptionRequest req,
            HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ehrService.amendSignedPrescription(actor, id, req, http.getRemoteAddr()));
    }

    @GetMapping("/prescriptions/{id}/pdf")
    public ResponseEntity<byte[]> downloadPrescriptionPdf(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "http://localhost:5173") String baseUrl,
            HttpServletRequest http) {
        byte[] pdf = ehrService.renderPrescriptionPdf(actor, id, baseUrl, http.getRemoteAddr());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        // Chrome can return an empty fetch response for PDFs with Content-Disposition.
        if (!MediaType.APPLICATION_PDF_VALUE.equals(http.getHeader(HttpHeaders.ACCEPT))) {
            headers.setContentDisposition(ContentDisposition.attachment().filename("ordonnance-" + id + ".pdf").build());
        }
        return new ResponseEntity<>(pdf, headers, HttpStatus.OK);
    }

    @GetMapping("/public/prescriptions/verify/{code}")
    public Map<String, Object> verifyPublic(@PathVariable String code) {
        return ehrService.verifyPrescriptionPublicly(code);
    }
}
